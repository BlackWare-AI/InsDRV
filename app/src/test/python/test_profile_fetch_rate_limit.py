import unittest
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
        self.assertIn("90", str(error.exception))

    def test_rate_limit_detection(self):
        self.assertTrue(is_rate_limit_error(RuntimeError("429 Client Error: Too Many Requests")))
        self.assertFalse(is_rate_limit_error(RuntimeError("profile not found")))


if __name__ == "__main__":
    unittest.main()
