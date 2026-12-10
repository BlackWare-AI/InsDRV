"""Profile lookup that stops cleanly when Instagram rate-limits requests."""

from __future__ import annotations

import re
from typing import Optional

from instaloader import Profile
from instaloader.exceptions import (
    ConnectionException,
    LoginRequiredException,
    ProfileNotExistsException,
    PrivateProfileNotFollowedException,
)

_IG_APP_ID = "936619743392459"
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


def _rate_limit_message(retry_after: Optional[str] = None) -> str:
    hint = f" Instagram Retry-After: {retry_after}." if retry_after else ""
    return (
        "Instagram temporarily limited requests (HTTP 429). InsDRV stopped further "
        "profile lookups to avoid extending the limit. Wait before retrying; repeated "
        "scans may prolong the restriction." + hint
    )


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
        raise InstagramRateLimitError(
            _rate_limit_message(response.headers.get("Retry-After"))
        )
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
    """Resolve a profile; never issue fallback requests after HTTP 429."""
    username = normalize_username(username)
    if not username or not re.fullmatch(r"[A-Za-z0-9._]+", username):
        raise ProfileNotExistsException(f"Invalid username: {username}")
    try:
        return Profile.from_username(loader.context, username)
    except ProfileNotExistsException:
        pass
    except (ConnectionException, LoginRequiredException) as exc:
        if is_rate_limit_error(exc):
            raise InstagramRateLimitError(_rate_limit_message()) from exc
        raise
    except Exception as exc:
        if is_rate_limit_error(exc):
            raise InstagramRateLimitError(_rate_limit_message()) from exc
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
