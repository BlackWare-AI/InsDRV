import unittest
from unittest.mock import patch

import instaloader_service.profile_fetch as profile_fetch
from types import SimpleNamespace

from instaloader_service.profile_fetch import (
    InstagramRateLimitError,
    _fetch_via_web_profile_info,
    is_rate_limit_error,
)


class FakeResponse:
    status_code = 429
    headers = {"Retry-After": "90"}


class FakeSession:
    headers = {"User-Agent": "InsDRV test"}

    def get(self, *args, **kwargs):
        return FakeResponse()


class ProfileFetchRateLimitTest(unittest.TestCase):
    def setUp(self):
        profile_fetch._rate_limited_until = 0.0
        profile_fetch._rate_limit_failure_count = 0

    def tearDown(self):
        profile_fetch._rate_limited_until = 0.0
        profile_fetch._rate_limit_failure_count = 0

    def test_http_429_and_retry_after_are_reported(self):
        loader = SimpleNamespace(
            context=SimpleNamespace(
                _session=FakeSession(),
                request_timeout=5,
                user_agent="InsDRV test",
            )
        )
        with self.assertRaises(InstagramRateLimitError) as error:
            _fetch_via_web_profile_info(loader, "example")
        self.assertIn("HTTP 429", str(error.exception))
        self.assertIn("seconds", str(error.exception))
        self.assertEqual(profile_fetch._retry_after_seconds("90"), 90)
        self.assertGreater(profile_fetch._rate_limited_until, 0)

    def test_rate_limit_cooldown_stops_followup_profile_requests(self):
        loader = SimpleNamespace(
            context=SimpleNamespace(
                _session=FakeSession(),
                request_timeout=5,
                user_agent="InsDRV test",
            )
        )
        with self.assertRaises(InstagramRateLimitError):
            _fetch_via_web_profile_info(loader, "example")

        with patch.object(profile_fetch.Profile, "from_username") as profile_request:
            with self.assertRaises(InstagramRateLimitError) as error:
                profile_fetch.fetch_profile(loader, "another_account")
            profile_request.assert_not_called()
            self.assertIn("seconds", str(error.exception))

    def test_missing_retry_after_uses_bounded_exponential_backoff(self):
        first = profile_fetch._activate_rate_limit()
        self.assertEqual(first, 60)
        profile_fetch._rate_limited_until = 0.0
        second = profile_fetch._activate_rate_limit()
        self.assertEqual(second, 120)

    def test_rate_limit_detection(self):
        self.assertTrue(is_rate_limit_error(RuntimeError("429 Client Error: Too Many Requests")))
        self.assertFalse(is_rate_limit_error(RuntimeError("profile not found")))


if __name__ == "__main__":
    unittest.main()
