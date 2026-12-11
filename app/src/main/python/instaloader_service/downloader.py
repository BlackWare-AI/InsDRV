"""Download orchestration with live progress callbacks."""

from __future__ import annotations

import hashlib
import json
import os
import re
import time
from typing import Any, Callable, Dict, Optional

import instaloader
from instaloader import Hashtag, Post

from instaloader_service.options import build_instaloader, profile_download_kwargs
from instaloader_service.profile_fetch import (
    fetch_profile,
    fetch_profile_or_raise_private,
    is_rate_limit_error,
    activate_rate_limit,
    reset_rate_limit_backoff,
    normalize_username,
)
from instaloader_service.progress import merge_progress
from instaloader_service.session import apply_session

_CANCELLED = False


def cancel_download() -> None:
    global _CANCELLED
    _CANCELLED = True


def is_cancelled() -> bool:
    return _CANCELLED


def _reset_cancel() -> None:
    global _CANCELLED
    _CANCELLED = False


def _check_cancelled(callback: Optional[Callable]) -> None:
    if _CANCELLED:
        merge_progress(callback, phase="cancelled", message="Download cancelled")
        raise InterruptedError("Download cancelled")


def _install_transfer_progress(
    loader: instaloader.Instaloader,
    callback: Optional[Callable],
    progress_state: Dict[str, Any],
) -> None:
    if callback is None:
        return

    original_write_raw = loader.context.write_raw

    def write_raw_with_progress(response: Any, filename: str) -> None:
        if not hasattr(response, "raw") or not hasattr(response, "headers"):
            original_write_raw(response, filename)
            return

        try:
            transfer_total = int(response.headers.get("Content-Length", ""))
        except (TypeError, ValueError):
            transfer_total = 0
        if transfer_total <= 0:
            transfer_total = None

        transfer_file = os.path.basename(filename)
        loader.context.log(filename, end=" ", flush=True)
        transferred = 0
        last_reported_at = 0.0
        with open(filename + ".temp", "wb") as output_file:
            while True:
                chunk = response.raw.read(64 * 1024)
                if not chunk:
                    break
                output_file.write(chunk)
                transferred += len(chunk)
                now = time.monotonic()
                if now - last_reported_at >= 0.2:
                    payload = dict(progress_state)
                    payload.update(
                        phase="transferring",
                        message=f"Downloading {transfer_file}",
                        transfer_file=transfer_file,
                        transfer_completed_bytes=transferred,
                        transfer_total_bytes=transfer_total,
                    )
                    callback(payload)
                    last_reported_at = now

        payload = dict(progress_state)
        payload.update(
            phase="transferring",
            message=f"Downloading {transfer_file}",
            transfer_file=transfer_file,
            transfer_completed_bytes=transferred,
            transfer_total_bytes=transfer_total,
        )
        callback(payload)
        os.replace(filename + ".temp", filename)
        completed_payload = dict(progress_state)
        completed_payload.update(
            phase="transferring",
            transfer_file=transfer_file,
            transfer_completed_bytes=transferred,
            transfer_total_bytes=transfer_total,
            downloaded_file_path=os.path.abspath(filename),
        )
        callback(completed_payload)

    loader.context.write_raw = write_raw_with_progress


def get_post_count(username: str, options: Dict[str, Any]) -> int:
    loader = build_instaloader(options)
    apply_session(
        loader,
        options.get("session_username"),
        options.get("session_cookies_json"),
    )
    profile = fetch_profile(loader, username)
    return profile.mediacount


def download_with_options(
    target_type: str,
    target_value: str,
    options: Dict[str, Any],
    progress_callback: Optional[Callable] = None,
) -> None:
    _reset_cancel()
    loader = build_instaloader(options)

    progress_state: Dict[str, Any] = {}

    def track_progress(payload: Dict[str, Any]) -> None:
        progress_state.update(payload)
        progress_state.pop("downloaded_file_path", None)
        if progress_callback is not None:
            progress_callback(payload)

    callback = track_progress if progress_callback is not None else None
    _install_transfer_progress(loader, callback, progress_state)

    apply_session(
        loader,
        options.get("session_username"),
        options.get("session_cookies_json"),
    )

    base_dir = options.get("base_dir") or os.path.join(
        os.environ.get("EXTERNAL_STORAGE", "/storage/emulated/0"),
        "Download",
        "InsDRV",
    )
    os.makedirs(base_dir, exist_ok=True)

    target_type = (target_type or "profile").strip().lower()
    target_value = normalize_username(target_value) if target_type == "profile" else target_value.strip()
    if not target_value:
        raise ValueError("Target value is required")

    if target_type == "profile":
        _download_profile(loader, target_value, options, base_dir, callback)
    elif target_type in {"post", "reel", "reels"}:
        shortcode = _normalize_shortcode(target_value)
        output_dir = options.get("dirname_pattern") or base_dir
        _download_single_post(loader, shortcode, output_dir, callback)
    elif target_type == "hashtag":
        _download_hashtag(loader, target_value, options, base_dir, callback)
    else:
        raise ValueError(f"Unsupported target type: {target_type}")

    merge_progress(callback, phase="finished", message="Download finished")


def _download_single_post(
    loader: instaloader.Instaloader,
    shortcode: str,
    output_dir: str,
    callback: Optional[Callable],
) -> None:
    merge_progress(callback, phase="starting", total=1, message="Downloading post")
    _check_cancelled(callback)
    loader.dirname_pattern = output_dir
    post = Post.from_shortcode(loader.context, shortcode)
    try:
        loader.download_post(post, target="")
        merge_progress(
            callback,
            phase="downloading",
            total=1,
            completed=1,
            current=shortcode,
            message="Post downloaded",
        )
    except Exception as exc:
        merge_progress(
            callback,
            phase="downloading",
            total=1,
            failed=1,
            current=shortcode,
            message=str(exc),
        )
        raise


def _download_hashtag(
    loader: instaloader.Instaloader,
    hashtag: str,
    options: Dict[str, Any],
    base_dir: str,
    callback: Optional[Callable],
) -> None:
    tag = hashtag.lstrip("#")
    loader.dirname_pattern = os.path.join(base_dir, f"hashtag_{tag}")
    os.makedirs(loader.dirname_pattern, exist_ok=True)
    posts = Hashtag.from_name(loader.context, tag).get_posts_resumable()
    max_count = options.get("max_count")
    total = int(max_count) if max_count else None
    completed = failed = skipped = 0

    merge_progress(callback, phase="starting", total=total, message=f"Downloading #{tag}")
    for index, post in enumerate(posts):
        _check_cancelled(callback)
        if total is not None and completed + failed + skipped >= total:
            break
        try:
            downloaded = loader.download_post(post, target=f"#{tag}")
            if downloaded:
                completed += 1
            else:
                skipped += 1
        except Exception:
            failed += 1
        merge_progress(
            callback,
            phase="downloading",
            total=total,
            completed=completed,
            failed=failed,
            skipped=skipped,
            current=post.shortcode,
            message=f"Post {index + 1}",
        )


def _download_profile_posts(
    loader: instaloader.Instaloader,
    profile,
    username: str,
    kwargs: Dict[str, Any],
    callback: Optional[Callable],
) -> None:
    posts = profile.get_posts()
    max_count = kwargs.get("max_count")
    total = min(profile.mediacount, max_count) if max_count else profile.mediacount
    completed = failed = skipped = 0
    post_filter = kwargs.get("post_filter")

    merge_progress(callback, phase="starting", total=total, message=f"Found {total} posts")
    for index, post in enumerate(posts):
        _check_cancelled(callback)
        if max_count is not None and completed + failed + skipped >= max_count:
            break
        if post_filter is not None and not post_filter(post):
            skipped += 1
            continue
        try:
            downloaded = loader.download_post(post, target=username)
            if downloaded:
                completed += 1
            else:
                skipped += 1
                if kwargs.get("fast_update"):
                    break
        except Exception:
            failed += 1
        merge_progress(
            callback,
            phase="downloading",
            total=total,
            completed=completed,
            failed=failed,
            skipped=skipped,
            current=post.shortcode,
            message=f"Post {index + 1} of {total}",
        )


def _download_profile(
    loader: instaloader.Instaloader,
    username: str,
    options: Dict[str, Any],
    base_dir: str,
    callback: Optional[Callable],
) -> None:
    profile = fetch_profile_or_raise_private(loader, username)
    kwargs = profile_download_kwargs(options)
    loader.dirname_pattern = options.get("dirname_pattern") or os.path.join(base_dir, username)
    os.makedirs(loader.dirname_pattern, exist_ok=True)

    if kwargs["profile_pic"]:
        _check_cancelled(callback)
        merge_progress(callback, phase="profile_pic", message="Downloading profile picture")
        try:
            loader.download_profilepic(profile)
        except Exception as exc:
            merge_progress(callback, phase="profile_pic", failed=1, message=str(exc))

    if kwargs["posts"]:
        _download_profile_posts(loader, profile, username, kwargs, callback)

    post_filter = kwargs.get("post_filter")
    storyitem_filter = kwargs.get("storyitem_filter")
    fast_update = kwargs.get("fast_update", False)

    extra_phases = [
        (
            "stories",
            kwargs["stories"],
            lambda: loader.download_stories(
                userids=[profile.userid],
                fast_update=fast_update,
                storyitem_filter=storyitem_filter,
            ),
        ),
        (
            "highlights",
            kwargs["highlights"],
            lambda: loader.download_highlights(
                profile.userid,
                fast_update=fast_update,
                storyitem_filter=storyitem_filter,
            ),
        ),
        (
            "reels",
            kwargs["reels"],
            lambda: loader.download_reels(profile, fast_update=fast_update, post_filter=post_filter),
        ),
        (
            "igtv",
            kwargs["igtv"],
            lambda: loader.download_igtv(profile, fast_update=fast_update, post_filter=post_filter),
        ),
        (
            "tagged",
            kwargs["tagged"],
            lambda: loader.download_tagged(profile, fast_update=fast_update, post_filter=post_filter),
        ),
    ]
    for phase, enabled, action in extra_phases:
        if not enabled:
            continue
        _check_cancelled(callback)
        merge_progress(callback, phase=phase, message=f"Downloading {phase}")
        try:
            action()
        except Exception as exc:
            merge_progress(callback, phase=phase, failed=1, message=str(exc))


def _normalize_shortcode(value: str) -> str:
    text = value.strip()
    if "instagram.com" in text:
        text = extract_shortcode(text)
    return text.split("?")[0].split("/")[0].strip()


def extract_shortcode(url_or_code: str) -> str:
    value = url_or_code.strip()
    patterns = [
        r"instagram\.com/p/([^/?#]+)",
        r"instagram\.com/reel/([^/?#]+)",
        r"instagram\.com/reels/([^/?#]+)",
        r"instagram\.com/tv/([^/?#]+)",
    ]
    for pattern in patterns:
        match = re.search(pattern, value)
        if match:
            return match.group(1)
    return value



def story_identity(owner_id: Any, media_id: Any) -> str:
    owner = str(owner_id).strip()
    media = str(media_id).strip()
    if not owner or not media:
        raise ValueError("Story identity requires both owner ID and media ID.")
    return f"{owner}:{media}"


def sha256_file(path: str) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as media_file:
        for chunk in iter(lambda: media_file.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def collect_stories(
    usernames_json: str,
    known_media_ids_json: str,
    base_dir: str,
    options: Dict[str, Any],
) -> str:
    """Collect active story media for selected accounts without opening story viewers."""
    _reset_cancel()
    raw_accounts = json.loads(usernames_json)
    known_story_keys = {str(value) for value in json.loads(known_media_ids_json)}
    if not isinstance(raw_accounts, list):
        raise ValueError("The selected account list is invalid.")

    selected_accounts: Dict[str, Optional[str]] = {}
    for entry in raw_accounts:
        if isinstance(entry, dict):
            username_value = entry.get("username", "")
            user_id_value = entry.get("user_id")
        else:
            username_value = entry
            user_id_value = None
        username = normalize_username(str(username_value))
        if not username:
            continue
        user_id = str(user_id_value).strip() if user_id_value not in (None, "", "null") else None
        if user_id and not user_id.isdigit():
            user_id = None
        if username not in selected_accounts or (not selected_accounts[username] and user_id):
            selected_accounts[username] = user_id

    if not selected_accounts:
        return json.dumps({
            "items": [], "errors": [], "resolved_accounts": {}, "rate_limited": False
        }, separators=(",", ":"))

    loader = build_instaloader(options)
    apply_session(
        loader,
        options.get("session_username"),
        options.get("session_cookies_json"),
    )
    if not loader.context.is_logged_in:
        raise RuntimeError("Instagram login is required to collect stories.")

    os.makedirs(base_dir, exist_ok=True)
    loader.download_pictures = True
    loader.download_videos = True
    loader.download_video_thumbnails = False
    loader.dirname_pattern = os.path.join(base_dir, "{target}", "{date_local:%Y-%m-%d}")
    loader.filename_pattern = "{date_utc:%Y-%m-%d_%H-%M-%S}_UTC_{mediaid}"

    resolved_accounts: Dict[str, str] = {}
    user_ids = []
    errors = []
    rate_limited = False

    for username, cached_user_id in selected_accounts.items():
        _check_cancelled(None)
        if cached_user_id:
            resolved_accounts[username] = cached_user_id
            user_ids.append(int(cached_user_id))
            continue
        try:
            profile = fetch_profile_or_raise_private(loader, username)
            user_id = str(profile.userid)
            resolved_accounts[username] = user_id
            user_ids.append(int(user_id))
        except Exception as exc:
            limit_message = activate_rate_limit(exc)
            errors.append({
                "username": username,
                "error": limit_message or (str(exc) or type(exc).__name__),
            })
            if limit_message:
                rate_limited = True
                break

    if not user_ids or rate_limited:
        return json.dumps({
            "items": [],
            "errors": errors,
            "resolved_accounts": resolved_accounts,
            "rate_limited": rate_limited,
        }, separators=(",", ":"))

    items = []
    try:
        for story in loader.get_stories(userids=user_ids):
            username = story.owner_username.lower()
            for item in story.get_items():
                _check_cancelled(None)
                media_id = str(item.mediaid)
                story_key = story_identity(item.owner_id, media_id)
                if story_key in known_story_keys:
                    continue

                date_local = item.date_local
                target_dir = os.path.join(base_dir, username, date_local.strftime("%Y-%m-%d"))
                filename = loader.format_filename(item, target=username)
                base_path = os.path.join(target_dir, filename)
                try:
                    loader.download_storyitem(item, target=username)
                    candidates = (
                        [base_path + ".mp4", base_path + ".jpg"]
                        if item.is_video
                        else [base_path + ".jpg"]
                    )
                    saved_path = next((path for path in candidates if os.path.isfile(path)), None)
                    if saved_path is None:
                        continue
                    file_hash = sha256_file(saved_path)
                    items.append({
                        "media_id": media_id,
                        "username": username,
                        "owner_id": str(item.owner_id),
                        "published_at": int(date_local.timestamp()),
                        "media_type": "video" if item.is_video and saved_path.endswith(".mp4") else "image",
                        "local_path": os.path.abspath(saved_path),
                        "sha256": file_hash,
                    })
                    known_story_keys.add(story_key)
                except Exception as exc:
                    limit_message = activate_rate_limit(exc)
                    errors.append({
                        "username": username,
                        "media_id": media_id,
                        "error": limit_message or type(exc).__name__,
                    })
                    if limit_message:
                        rate_limited = True
                        break
            if rate_limited:
                break
    except Exception as exc:
        limit_message = activate_rate_limit(exc)
        if not limit_message:
            raise
        errors.append({"username": "*", "error": limit_message})
        rate_limited = True

    if not rate_limited:
        reset_rate_limit_backoff()
    return json.dumps({
        "items": items,
        "errors": errors,
        "resolved_accounts": resolved_accounts,
        "rate_limited": rate_limited,
    }, separators=(",", ":"))


def fetch_followees(username: str, options: Dict[str, Any], limit: int = 300) -> str:
    """Return a bounded list of accounts followed by the signed-in Instagram user."""
    _reset_cancel()
    username = normalize_username(username)
    bounded_limit = max(1, min(int(limit), 1000))
    if not username:
        raise ValueError("The signed-in Instagram username is missing.")

    loader = build_instaloader(options)
    apply_session(
        loader,
        options.get("session_username"),
        options.get("session_cookies_json"),
    )
    if not loader.context.is_logged_in:
        raise RuntimeError("Instagram login is required to load followed accounts.")

    profile = fetch_profile(loader, username)
    accounts = []
    truncated = False
    try:
        for followee in profile.get_followees():
            _check_cancelled(None)
            accounts.append({
                "username": normalize_username(str(followee.username)),
                "user_id": str(followee.userid),
                "full_name": str(getattr(followee, "full_name", "") or ""),
                "profile_picture_url": str(getattr(followee, "profile_pic_url", "") or ""),
                "is_private": bool(getattr(followee, "is_private", False)),
            })
            if len(accounts) >= bounded_limit:
                truncated = True
                break
    except Exception as exc:
        limit_message = activate_rate_limit(exc)
        if limit_message:
            raise RuntimeError(limit_message) from exc
        raise

    return json.dumps(
        {"accounts": accounts, "truncated": truncated},
        separators=(",", ":"),
    )
