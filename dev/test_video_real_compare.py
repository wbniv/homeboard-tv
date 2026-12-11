#!/usr/bin/env python3
"""Host-only checks for dev/video-real-compare.py: a frame against itself, against a shifted timestamp, against a
different video, against a black screen, and a device-like screenshot (letterboxed, noisy).
Run: python3 -I -m unittest dev.test_video_real_compare   (or python3 -I dev/test_video_real_compare.py)
Skipped when the channel videos are not downloaded (artifacts/video-fixtures/serve/real_*.mp4)."""
import importlib.util
import subprocess
import tempfile
import unittest
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
SERVE = ROOT / 'artifacts/video-fixtures/serve'
A = SERVE / 'real_TIk49kxEN4I.mp4'   # 192 s, varied picture
B = SERVE / 'real_52PXkCp3oKU.mp4'   # a different video
DARK = SERVE / 'real_oXRVlcC93JI.mp4'
spec = importlib.util.spec_from_file_location('video_real_compare', Path(__file__).with_name('video-real-compare.py'))
vrc = importlib.util.module_from_spec(spec)
spec.loader.exec_module(vrc)


def device_png(dirname, src, t, name, vf='noise=alls=3:allf=t'):
    """A synthetic 1920x1080 screenshot: the frame at t letterboxed (1440x1080 at x=240), with a little noise."""
    out = Path(dirname) / name
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-ss', str(t), '-i', str(src), '-frames:v', '1', '-vf',
                    f'scale=1440:1080,pad=1920:1080:240:0:black,{vf}', str(out)], check=True)
    return out


class Pure(unittest.TestCase):
    def test_expected_rect_pillarbox(self):
        self.assertEqual(vrc.expected_rect(320, 240, 1920, 1080), (240, 0, 1440, 1080))

    def test_expected_rect_letterbox(self):
        self.assertEqual(vrc.expected_rect(1280, 720, 1920, 1080), (0, 0, 1920, 1080))
        self.assertEqual(vrc.expected_rect(2560, 1080, 1920, 1080)[1:], (135, 1920, 810))

    def test_verdict_thresholds(self):
        v = vrc.verdict
        self.assertEqual(v(5, 0.95, 40, 40), 'PASS')
        self.assertEqual(v(12.5, 0.95, 40, 40), 'WEAK')          # mad just over the PASS limit
        self.assertEqual(v(5, 0.85, 40, 40), 'WEAK')             # corr just under the PASS limit
        self.assertEqual(v(26, 0.95, 40, 40), 'FAIL')
        self.assertEqual(v(5, 0.70, 40, 40), 'FAIL')
        self.assertEqual(v(4, None, 0.5, 0.5), 'PASS-FLAT')      # black against black
        self.assertEqual(v(40, None, 0.5, 40), 'FAIL')           # black screen, real picture expected
        self.assertEqual(v(6, 0.6, 5, 5), 'WEAK')                # dark, low contrast: never better than WEAK
        self.assertEqual(v(6, 0.3, 5, 5), 'FAIL')

    def test_similarity_identical_and_flat(self):
        g = np.random.default_rng(1).uniform(0, 255, (48, 64)).astype(np.float32)
        self.assertEqual(vrc.similarity(g, g)[0], 0.0)
        self.assertAlmostEqual(vrc.similarity(g, g)[1], 1.0, places=5)
        self.assertIsNone(vrc.similarity(g, np.zeros_like(g))[1])


@unittest.skipUnless(A.is_file() and B.is_file() and DARK.is_file(), 'channel videos not downloaded')
class WithVideos(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.TemporaryDirectory()
        cls.a40 = device_png(cls.tmp.name, A, 40, 'a40.png')
        cls.black = Path(cls.tmp.name) / 'black.png'
        Image.new('RGB', (1920, 1080)).save(cls.black)

    @classmethod
    def tearDownClass(cls):
        cls.tmp.cleanup()

    def test_same_frame_passes_at_zero_offset(self):
        r = vrc.compare(self.a40, A, 40)
        self.assertEqual(r['verdict'], 'PASS', r)
        self.assertEqual(r['rect'], [240, 0, 1440, 1080])
        self.assertAlmostEqual(r['offset'], 0.0, places=2)
        self.assertLess(r['mad'], 8)
        self.assertGreater(r['corr'], 0.93)
        self.assertEqual(r['warnings'], [])

    def test_clean_self_comparison_is_near_perfect(self):
        png = device_png(self.tmp.name, A, 75, 'a75.png', vf='null')
        r = vrc.compare(png, A, 75)
        self.assertEqual(r['verdict'], 'PASS')
        self.assertLess(r['mad'], 2)
        self.assertGreater(r['corr'], 0.99)

    def test_shifted_timestamp_is_found_as_offset(self):
        r = vrc.compare(self.a40, A, 42.5)     # the screenshot shows 40 s; the caller expected 42.5 s
        self.assertEqual(r['verdict'], 'PASS')
        self.assertAlmostEqual(r['offset'], -2.5, delta=0.3)
        self.assertEqual(vrc.verdict(r['mad_at_seconds'], r['corr_at_seconds'], r['device_std'], r['host_std']), 'FAIL')

    def test_shift_beyond_the_search_window_fails(self):
        self.assertEqual(vrc.compare(self.a40, A, 100)['verdict'], 'FAIL')

    def test_different_video_fails(self):
        self.assertEqual(vrc.compare(self.a40, B, 40)['verdict'], 'FAIL')

    def test_black_screen_fails_against_a_real_picture(self):
        r = vrc.compare(self.black, A, 40)
        self.assertEqual(r['verdict'], 'FAIL')
        self.assertIsNone(r['corr'])

    def test_black_screen_matches_the_black_start(self):
        black_start = SERVE / 'real_MFUa0ZCAS50.mp4'    # black for its first 5 s
        if not black_start.is_file():
            self.skipTest('real_MFUa0ZCAS50.mp4 not downloaded')
        self.assertEqual(vrc.compare(self.black, black_start, 2, search=1.0)['verdict'], 'PASS-FLAT')

    def test_dark_video_matches_itself_but_not_another_dark_video(self):
        png = device_png(self.tmp.name, DARK, 38, 'dark38.png')
        self.assertIn(vrc.compare(png, DARK, 38)['verdict'], ('PASS', 'WEAK'))
        other = SERVE / 'real_aXNZIq05c_s.mp4'
        if other.is_file():
            self.assertEqual(vrc.compare(png, other, 38)['verdict'], 'FAIL')

    def test_stretched_picture_is_flagged(self):
        png = device_png(self.tmp.name, A, 40, 'stretch.png', vf='null')
        img = Image.open(png)
        full = Image.open(png).resize((1920, 1080))
        full.paste(img.crop((240, 0, 1680, 1080)).resize((1920, 1080)))
        full.save(png)
        r = vrc.compare(png, A, 40)
        self.assertTrue(r['warnings'], r)

    def test_cli_exit_status_and_json(self):
        import json
        script = str(Path(__file__).with_name('video-real-compare.py'))
        ok = subprocess.run(['python3', '-I', script, str(self.a40), str(A), '40', '--json'], capture_output=True, text=True)
        self.assertEqual(ok.returncode, 0, ok.stderr)
        self.assertEqual(json.loads(ok.stdout)['verdict'], 'PASS')
        bad = subprocess.run(['python3', '-I', script, str(self.a40), str(B), '40'], capture_output=True, text=True)
        self.assertEqual(bad.returncode, 11)
        gone = subprocess.run(['python3', '-I', script, '/nonexistent.png', str(A), '40'], capture_output=True, text=True)
        self.assertEqual(gone.returncode, 2)


if __name__ == '__main__':
    unittest.main()
