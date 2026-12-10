"""Tests for story identity and media integrity helpers."""

import hashlib
import tempfile
import unittest
from pathlib import Path

from instaloader_service.downloader import sha256_file, story_identity


class StoryIdentityTest(unittest.TestCase):
    def test_identity_is_scoped_to_story_owner(self):
        self.assertEqual(story_identity("100", "900"), "100:900")
        self.assertNotEqual(story_identity("100", "900"), story_identity("200", "900"))

    def test_identity_requires_both_values(self):
        with self.assertRaises(ValueError):
            story_identity("", "900")
        with self.assertRaises(ValueError):
            story_identity("100", "")


class StoryHashTest(unittest.TestCase):
    def test_sha256_file_reads_large_files_in_chunks(self):
        content = (b"story-media-" * 200_000) + b"end"
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "story.mp4"
            path.write_bytes(content)
            self.assertEqual(sha256_file(str(path)), hashlib.sha256(content).hexdigest())


if __name__ == "__main__":
    unittest.main()
