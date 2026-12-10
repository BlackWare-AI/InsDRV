"""Profile lookup that stops cleanly when Instagram rate-limits requests."""

from __future__ import annotations

import math
import re
import time
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from typing import Optional

from instaloader import Profile
from instaloader.exceptions import (
    ConnectionException,
    LoginRequiredException,
    ProfileNotExistsException,
    PrivateProfileNotFollowedException,
)

_IG_APP_ID = "936619743392459"
_RATE_LIMIT_INITIAL_BACKOFF_SECONDS = 60
_RATE_LIMIT_MAX_BACKOFF_SECONDS = 15 * 60
_rate_limited_until = 0.0
_rate_limit_failure_count = 0

_DEFAULT_USER_AGENT = (
    "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP2A.240805.005) "
    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36"
)


class InstagramRateLimitError(RuntimeError):
    """Instagram returned HTTP 429; do not send a fallback request."""


def is_rate_limit_error(error: BaseException) -> bool:
    response = getattr(error, "response", None)
    if getattr(response, "status_code", None) == 429:
        return True
    message = str(error).lower()
    return "429" in message or "too many requests" in message or "rate limit" in message


def _retry_after_seconds(value: Optional[str]) -> Optional[int]:
    if not value:
        return None
    try:
        return max(1, int(float(value.strip())))
    except (TypeError, ValueError):
        try:
            retry_at = parsedate_to_datetime(value)
            if retry_at.tzinfo is None:
                retry_at = retry_at.replace(tzinfo=timezone.utc)
            return max(1, int((retry_at - datetime.now(timezone.utc)).total_seconds()))
        except (TypeError, ValueError, OverflowError):
            return None


def _retry_after_from_error(error: BaseException) -> Optional[int]:
    response = getattr(error, "response", None)
    headers = getattr(response, "headers", None)
    return _retry_after_seconds(headers.get("Retry-After") if headers else None)


def activate_rate_limit(error: BaseException) -> Optional[str]:
    """Stop further Instagram requests when any story/profile endpoint returns HTTP 429."""
    if isinstance(error, InstagramRateLimitError):
        return str(error)
    if not is_rate_limit_error(error):
        return None
    wait_seconds = _activate_rate_limit(_retry_after_from_error(error))
    return _rate_limit_message(wait_seconds)


def _activate_rate_limit(retry_after: Optional[int] = None) -> int:
    global _rate_limited_until, _rate_limit_failure_count
    if retry_after is not None:
        duration = retry_after
    else:
        _rate_limit_failure_count += 1
        duration = min(
            _RATE_LIMIT_INITIAL_BACKOFF_SECONDS * (2 ** (_rate_limit_failure_count - 1)),
            _RATE_LIMIT_MAX_BACKOFF_SECONDS,
        )
    _rate_limited_until = max(_rate_limited_until, time.monotonic() + duration)
    return max(1, math.ceil(_rate_limited_until - time.monotonic()))


def reset_rate_limit_backoff() -> None:
    global _rate_limited_until, _rate_limit_failure_count
    _rate_limited_until = 0.0
    _rate_limit_failure_count = 0


def _rate_limit_message(wait_seconds: Optional[int] = None) -> str:
    duration = wait_seconds or _RATE_LIMIT_INITIAL_BACKOFF_SECONDS
    return (
        "Instagram temporarily limited requests (HTTP 429). InsDRV stopped further "
        f"profile requests for approximately {duration} seconds. Wait before retrying; "
        "repeated scans may prolong the restriction."
    )


def _ensure_rate_limit_cleared() -> None:
    remaining = math.ceil(_rate_limited_until - time.monotonic())
    if remaining > 0:
        raise InstagramRateLimitError(_rate_limit_message(remaining))


def normalize_username(username: str) -> str:
    value = username.strip().lstrip("@")
    value = value.split("/")[0].split("?")[0]
    return value.lower()


def _web_headers(loader, username: str) -> dict:
    session = loader.context._session
    user_agent = (
        session.headers.get("User-Agent")
        or getattr(loader.context, "user_agent", None)
        or _DEFAULT_USER_AGENT
    )
    return {
        "User-Agent": user_agent,
        "Accept": "*/*",
        "Accept-Language": "en-US,en;q=0.9",
        "X-IG-App-ID": _IG_APP_ID,
        "X-Requested-With": "XMLHttpRequest",
        "Referer": f"https://www.instagram.com/{username}/",
        "Origin": "https://www.instagram.com",
    }


def _fetch_via_web_profile_info(loader, username: str) -> Profile:
    url = f"https://www.instagram.com/api/v1/users/web_profile_info/?username={username}"
    response = loader.context._session.get(
        url,
        headers=_web_headers(loader, username),
        timeout=loader.context.request_timeout,
    )
    if response.status_code == 429:
        wait_seconds = _activate_rate_limit(
            _retry_after_seconds(response.headers.get("Retry-After"))
        )
        raise InstagramRateLimitError(_rate_limit_message(wait_seconds))
    if response.status_code == 404:
        raise ProfileNotExistsException(f"Profile {username} does not exist.")
    if response.status_code in {401, 403}:
        raise LoginRequiredException(
            "Instagram blocked this request. Log in from the Login screen and try again."
        )
    response.raise_for_status()
    payload = response.json()
    user = (payload.get("data") or {}).get("user")
    if not user:
        raise ProfileNotExistsException(f"Profile {username} does not exist.")
    return Profile(loader.context, user)


def fetch_profile(loader, username: str) -> Profile:
    """Resolve a profile; stop requesting profiles during an active 429 cooldown."""
    _ensure_rate_limit_cleared()
    username = normalize_username(username)
    if not username or not re.fullmatch(r"[A-Za-z0-9._]+", username):
        raise ProfileNotExistsException(f"Invalid username: {username}")
    try:
        return Profile.from_username(loader.context, username)
    except ProfileNotExistsException:
        pass
    except (ConnectionException, LoginRequiredException) as exc:
        if is_rate_limit_error(exc):
            wait_seconds = _activate_rate_limit(_retry_after_from_error(exc))
            raise InstagramRateLimitError(_rate_limit_message(wait_seconds)) from exc
        raise
    except Exception as exc:
        if is_rate_limit_error(exc):
            wait_seconds = _activate_rate_limit(_retry_after_from_error(exc))
            raise InstagramRateLimitError(_rate_limit_message(wait_seconds)) from exc
        # Non-rate-limit GraphQL errors may use the REST fallback.
    try:
        return _fetch_via_web_profile_info(loader, username)
    except InstagramRateLimitError:
        raise
    except ProfileNotExistsException as exc:
        if getattr(loader.context, "username", None):
            raise
        raise ProfileNotExistsException(
            f"Could not load profile '{username}'. Instagram may block anonymous "
            "access — open Login, sign in, and retry."
        ) from exc


def fetch_profile_or_raise_private(loader, username: str) -> Profile:
    profile = fetch_profile(loader, username)
    if (
        profile.is_private
        and not profile.followed_by_viewer
        and not getattr(loader.context, "username", None)
    ):
        raise PrivateProfileNotFollowedException(
            f"Profile {username} is private. Log in with an account that follows it."
        )
    return profile
