import json
import tempfile
import unittest
from types import SimpleNamespace
from unittest.mock import patch

import instaloader_service.downloader as downloader
import instaloader_service.profile_fetch as profile_fetch


class FakeLoader:
    def __init__(self, stories):
        self.context = SimpleNamespace(is_logged_in=True)
        self.stories = stories
        self.requested_user_ids = None

    def get_stories(self, userids):
        self.requested_user_ids = userids
        if isinstance(self.stories, Exception):
            raise self.stories
        return iter(self.stories)


class StoryCollectionPipelineTest(unittest.TestCase):
    def setUp(self):
        profile_fetch._rate_limited_until = 0.0

    def tearDown(self):
        profile_fetch._rate_limited_until = 0.0

    def run_collector(self, loader, selected_accounts):
        with tempfile.TemporaryDirectory() as directory:
            with patch.object(downloader, "build_instaloader", return_value=loader), \
                 patch.object(downloader, "apply_session"):
                return json.loads(
                    downloader.collect_stories(
                        json.dumps(selected_accounts),
                        "[]",
                        directory,
                        {"session_username": "signed_in_user"},
                    )
                )

    def test_cached_numeric_id_skips_profile_resolution(self):
        loader = FakeLoader([])
        with patch.object(downloader, "fetch_profile_or_raise_private") as profile_lookup:
            result = self.run_collector(
                loader,
                [{"username": "selected_account", "user_id": "12345"}],
            )
        profile_lookup.assert_not_called()
        self.assertEqual(loader.requested_user_ids, [12345])
        self.assertEqual(result["resolved_accounts"], {"selected_account": "12345"})
        self.assertFalse(result["rate_limited"])

    def test_followee_discovery_returns_profile_metadata_and_obeys_limit(self):
        loader = FakeLoader([])
        followees = [
            SimpleNamespace(
                username="first_user",
                userid=111,
                full_name="First User",
                profile_pic_url="https://example.invalid/first.jpg",
                is_private=True,
            ),
            SimpleNamespace(
                username="second_user",
                userid=222,
                full_name="Second User",
                profile_pic_url="https://example.invalid/second.jpg",
                is_private=False,
            ),
        ]
        own_profile = SimpleNamespace(get_followees=lambda: iter(followees))
        with patch.object(downloader, "build_instaloader", return_value=loader), \
             patch.object(downloader, "apply_session"), \
             patch.object(downloader, "fetch_profile", return_value=own_profile):
            result = json.loads(
                downloader.fetch_followees(
                    "signed_in_user",
                    {"session_username": "signed_in_user"},
                    limit=1,
                )
            )
        self.assertEqual(len(result["accounts"]), 1)
        self.assertEqual(result["accounts"][0]["user_id"], "111")
        self.assertEqual(result["accounts"][0]["full_name"], "First User")
        self.assertTrue(result["accounts"][0]["is_private"])
        self.assertTrue(result["truncated"])

    def test_story_endpoint_429_stops_scan_and_sets_cooldown(self):
        loader = FakeLoader(RuntimeError("429 Client Error: Too Many Requests"))
        result = self.run_collector(
            loader,
            [{"username": "selected_account", "user_id": "12345"}],
        )
        self.assertTrue(result["rate_limited"])
        self.assertTrue(result["errors"])
        self.assertGreater(profile_fetch._rate_limited_until, 0)


if __name__ == "__main__":
    unittest.main()
