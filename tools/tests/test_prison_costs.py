# SPDX-License-Identifier: Apache-2.0
"""Synthetic performance observations. No native timings."""

from copy import deepcopy
import json
from pathlib import Path
import tempfile
import unittest

import test_prison_spatial_fixture as fixtures
import prison_costs as costs
import prison_spatial_fixture as spatial


def timed(output, reading=False):
    data = fixtures.PrisonSpatialFixtureTest().paired_report(output, reading)
    prefix = 'actual-cold-body-' if reading else 'original-noise-stage-'
    points = sorted(json.loads(s[len(prefix):]) for s in data['checks'] if s.startswith(prefix))
    bodies = [dict(x=x, z=z, nonAir=1024, entityStates=1, lightCorrect=True) for x, z in points]
    rows = []

    def sample(phase, x, z):
        rows.append(dict(phase=phase, x=x, z=z, startNs=len(rows)*30, durationNs=10, failed=False))

    sample('plan', -1, 0)
    if not reading:
        for x, z in points:
            sample('requestNoise', x, z)
            sample('emit', x, z)
            sample('light', x, z)
        for i in range(data['nativeNoiseChunks'] - len(points)):
            sample('emit', 100, i)
    for x, z in points:
        sample('requestFull', x, z)
    data['costs'] = dict(samples=rows, windowNs=len(rows)*30, overflow=False, bodies=bodies)
    (output / 'prison-spatial-proof.json').write_text(json.dumps(data))
    return data


class SpatialCosts(unittest.TestCase):
    def test_overlapping_tasks_and_ranks(self):
        rows = [dict(x=i, z=-i, startNs=i, durationNs=i+1) for i in range(20)]
        self.assertEqual(costs.distribution(rows), dict(count=20, medianNs=10, p95Ns=19, maxNs=20,
                                                       slowest=(19, -19), unionNs=39, over50ms=0))

    def test_cold_body_witness_excludes_clock_but_checks_counts(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            run, output, cohort = fixtures.PrisonSpatialFixtureTest().court_fixture(root)
            cohort['courts'].update(constructionVersion=7, costs=True)
            writer = timed(output)
            result = spatial.finish(run, output, cohort, 42, 0)
            self.assertTrue(result['passed'], result.get('snapshotError'))
            source = spatial.snapshot(output / 'spatial-snapshot')
            fresh, read = root / 'fresh', root / 'read'
            fresh.mkdir()
            read.mkdir()
            spatial.stage(*source, fresh, cohort)
            reader = timed(read, True)
            reader['costs']['samples'][0]['durationNs'] = 19
            report = costs.compare(writer, reader)
            self.assertEqual(report['reader']['phases']['emit']['count'], 0)
            self.assertEqual(report['writer']['selected']['emit']['count'], writer['chunkCount'])
            path = read / 'prison-spatial-proof.json'
            path.write_text(json.dumps(reader))
            self.assertTrue(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])
            reader['costs']['bodies'][0]['nonAir'] += 1
            path.write_text(json.dumps(reader))
            with self.assertRaisesRegex(ValueError, 'witness changed'):
                costs.compare(writer, reader)
            self.assertFalse(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])
            self.assertEqual(source, spatial.snapshot(source[0]))

    def test_incomplete_windows_and_unrelated_samples(self):
        with tempfile.TemporaryDirectory() as tmp:
            data = timed(Path(tmp))
            for alter in (lambda c: c.update(overflow=True), lambda c: c['samples'].pop(),
                          lambda c: c['samples'][0].pop('failed'), lambda c: c['samples'][1].update(failed=True),
                          lambda c: c['samples'][2].update(z=100), lambda c: c['samples'][3].update(x=100),
                          lambda c: c['samples'][1].update(durationNs=1000),
                          lambda c: c['samples'][-1].update(durationNs=999),
                          lambda c: c['bodies'][1].update(lightCorrect=False),
                          lambda c: c['bodies'][0].update(entityStates=True)):
                bad = deepcopy(data)
                alter(bad['costs'])
                with self.assertRaises(ValueError):
                    costs.summarize(bad, False)

    def test_cold_emission_and_stale_reader_refused(self):
        with tempfile.TemporaryDirectory() as tmp:
            writer, reader = timed(Path(tmp)), timed(Path(tmp), True)
            with self.assertRaises(ValueError):
                costs.compare(writer, dict(reader, sourceWriterPid=41))
            reader['costs']['samples'].insert(0, dict(reader['costs']['samples'][0], phase='emit'))
            reader['nativeNoiseChunks'] = 1
            with self.assertRaisesRegex(ValueError, 'regeneration'):
                costs.compare(writer, reader)
