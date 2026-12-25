import json
import unittest
from pathlib import Path

CORE = Path(__file__).resolve().parents[2] / 'reflection/src/main/resources/assets/reflection/shaders/core'


class MirrorResourcesTest(unittest.TestCase):
    def test_mirror_program(self):
        program = json.loads((CORE / 'mirror.json').read_text())
        for stage in ('vertex', 'fragment'):
            self.assertEqual('reflection:mirror', program[stage])
        self.assertEqual([{'name': 'Reflection'}, {'name': 'SceneDepth'}], program['samplers'])
        self.assertEqual('MirrorClip', program['uniforms'][0]['name'])

    def test_mirror_depth_correction_is_local_and_bounded(self):
        fragment = (CORE / 'mirror.fsh').read_text()
        self.assertIn('min(0.75 * fwidth(gl_FragCoord.z), 0.00075 * gl_FragCoord.w * gl_FragCoord.w)', fragment)
        self.assertIn('gl_FragDepth = max(0.0, gl_FragCoord.z - (Bounce <= 0 ? jitter : childBias));', fragment)
        # At near 0.05 the slope correction alone must not pull the pane through
        # a foreground surface 1/64 block closer to the eye.
        for distance in (0.06, 0.5, 1, 3, 6, 12):
            separation = 0.05 * (1 / (distance - 1 / 64) - 1 / distance)
            self.assertLess(0.00075 / distance**2, separation)

    def test_child_depth_bias_keeps_foreground_occlusion(self):
        fragment = (CORE / 'mirror.fsh').read_text()
        self.assertIn('float childBias = (1.0 - gl_FragCoord.z) * gl_FragCoord.w / 512.0;', fragment)
        self.assertIn("gl_Position.z -= 0.00000024 * gl_Position.w;", (CORE / "mirror.vsh").read_text())
        for eye in (0.06, 0.5, 1, 3, 6, 12, 64, 256):
            near = eye + 0.002
            far = max(48, near + 32)
            for distance in (near, eye + 1, eye + 6, eye + 32):
                depth = (1 - near / distance) / (1 - near / far)
                separation = near * (1 / (distance - 1 / 64) - 1 / distance) / (1 - near / far)
                self.assertLess(0.00000024 / 2 + (1 - depth) / (512 * distance), separation)
