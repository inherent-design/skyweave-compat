# SPDX-License-Identifier: Apache-2.0
"""Synthetic generation snapshots, including the shape of a 220-poll timeout."""

from copy import deepcopy
import unittest

from test_prison_journey import pair, stalled
from prison_journey import describe_stage, validate

STARTS = 'minecraft:structure_starts'
REFERENCES = 'minecraft:structure_references'


def traced(writer):
    setup = writer['setup']
    samples = setup['samples']
    snapshots = []
    setup['generation'] = dict(referenceRadius=8, fullRadius=11, radius=13, snapshots=snapshots)
    x, z = setup['chunkX'], setup['chunkZ']
    for i, sample in enumerate(samples, 1):
        if i == 1 or i % 20 == 0 or i == len(samples):
            ready = sample['future'] == 'succeeded'
            cells = list('f' * 729 if ready else 's' * 729)
            if not ready:
                cells[5 * 27 + 5] = 'e'
                cells[22 * 27 + 13] = '?'
                cells[0] = '-'
            starts = dict(entered=4, returned=4, completed=4, failed=0, threw=0)
            row = dict(serverTick=sample['serverTick'], cells=''.join(cells), overflow=False, tasks={STARTS: starts})
            if ready:
                for stage in [REFERENCES, 'minecraft:biomes', 'minecraft:noise']:
                    row['tasks'][stage] = dict(starts)
            if not ready:
                starts['entered'] += 1
                row['running'] = dict(id=5, x=x-8, z=z-8, stage=STARTS, ageMs=i*50, frames=['worker.task'])
            snapshots.append(row)
    return writer


def report(writer):
    return describe_stage(writer, require_generation=True)['generation']


class GenerationReports(unittest.TestCase):
    def test_two_unfinished_starts_and_bounded_caller_evidence(self):
        # Synthetic final pattern from the failed native Y97 writer. No
        # assumption that a given stack frame identifies the responsible mod.
        writer = traced(stalled())
        trace = writer['setup']['generation']
        trace['runningLimit'] = 2
        rows = trace['snapshots']
        for row in rows:
            grid = list('s' * 729)
            grid[10 * 27 + 16] = grid[16 * 27 + 15] = 'e'
            row['cells'] = ''.join(grid)
            row['tasks'][STARTS].update(entered=729, returned=727, completed=727)
            row['running'].update(id=42, x=108, z=366, frames=['noise.sample'] * 12,
                                  callers=['structure.start'] * 16, omitted=7)
            row['secondRunning'] = dict(id=98, x=109, z=360, stage=STARTS, ageMs=1)
        summary = report(writer)
        self.assertEqual(summary['first16FinalReferenceGaps'], [(109, 360, 'e'), (108, 366, 'e')])
        self.assertEqual(summary['timeline'][-1]['secondRunning']['id'], 98)
        for mutate in (lambda row: row.pop('secondRunning'), lambda row: row['secondRunning'].update(id=41),
                       lambda row: row['running'].update(callers=['a'] * 17),
                       lambda row: row['running'].update(omitted=-1),
                       lambda row: row['secondRunning'].update(callers=[])):
            invalid = deepcopy(writer)
            mutate(invalid['setup']['generation']['snapshots'][-1])
            with self.assertRaises(ValueError):
                report(invalid)
        last = rows[-1]
        last['running'] = last.pop('secondRunning')
        last['tasks'][STARTS].update(returned=728, completed=728)
        self.assertEqual(report(writer)['timeline'][-1]['running']['id'], 98)

    def test_complete_pair_and_older_format(self):
        writer, reader, marker = pair()
        validate(writer, reader, marker)
        with self.assertRaisesRegex(ValueError, 'missing generation'):
            validate(writer, reader, marker, require_generation=True)
        with self.assertRaisesRegex(ValueError, 'missing generation'):
            report(writer)
        traced(writer)
        validate(writer, reader, marker, require_generation=True)
        self.assertEqual([p['tick'] for p in report(writer)['timeline']], [12, 14])
        writer['setup']['generation']['snapshots'].pop()
        with self.assertRaisesRegex(ValueError, 'cadence'):
            validate(writer, reader, marker)

    def test_strict_pair_needs_completion_evidence_for_every_boundary(self):
        writer, reader, marker = pair()
        traced(writer)
        for row in writer['setup']['generation']['snapshots']:
            del row['tasks'][REFERENCES]
        self.assertEqual(report(writer)['withoutCompletion'], [REFERENCES])
        with self.assertRaisesRegex(ValueError, 'incomplete generation'):
            validate(writer, reader, marker, require_generation=True)

    def test_first_failure_retained_even_if_the_pair_would_otherwise_pass(self):
        writer, reader, marker = pair()
        traced(writer)
        final = writer['setup']['generation']['snapshots'][-1]
        final['tasks'][STARTS].update(entered=5, returned=5, failed=1)
        final['firstFailure'] = dict(id=17, x=106, z=363, stage=STARTS, ageMs=5,
                                     type='java.lang.RuntimeException', synchronous=False)
        self.assertFalse(report(writer)['withoutCompletion'])
        with self.assertRaisesRegex(ValueError, 'observed generation failure'):
            validate(writer, reader, marker, require_generation=True)

    def test_timeout_with_distinct_dependency_edges(self):
        writer = stalled()
        writer['setup'].update(chunkX=-106, chunkZ=-363)
        summary = report(traced(writer))
        self.assertEqual(summary['first16FinalReferenceGaps'], [(-114, -371, 'e')])
        timeline = summary['timeline']
        self.assertEqual(len(timeline), 12)
        self.assertEqual(timeline[-1]['startsMissingForFull'], 2)
        self.assertEqual(timeline[-1]['startsMissingForReferences'], 1)
        self.assertEqual(timeline[-1]['changedCells'], 0)
        self.assertEqual(timeline[-1]['running']['ageMs'], 11000)
        self.assertIsNone(describe_stage(writer)['readyAt'])

    def test_running_then_outstanding_then_completed(self):
        writer = traced(stalled())
        rows = writer['setup']['generation']['snapshots']
        for row in rows[1:]:
            row['pending'] = row.pop('running')
            del row['pending']['frames']
            row['tasks'][STARTS]['returned'] += 1
        final = rows[-1]
        final.pop('pending')
        final['tasks'][STARTS]['completed'] += 1
        final['cells'] = final['cells'].replace('e', 's')
        timeline = report(writer)['timeline']
        self.assertEqual(timeline[1]['pending']['id'], timeline[0]['running']['id'])
        self.assertEqual(timeline[-1]['changedCells'], 1)
        self.assertEqual(timeline[-1]['startsMissingForReferences'], 0)
        rows[1]['pending']['stage'] = REFERENCES
        with self.assertRaises(ValueError):
            report(writer)

    def test_native_failure_synchronous_and_asynchronous(self):
        for sync in (True, False):
            writer = traced(stalled())
            row = writer['setup']['generation']['snapshots'][-1]
            failure = row.pop('running')
            failure.pop('frames')
            failure.update(synchronous=sync, type='java.lang.IllegalStateException')
            row['firstFailure'] = failure
            stats = row['tasks'][STARTS]
            if not sync:
                stats['returned'] += 1
            stats['threw' if sync else 'failed'] += 1
            self.assertEqual(report(writer)['timeline'][-1]['firstFailure'], failure)
            failure['synchronous'] = not sync
            with self.assertRaisesRegex(ValueError, 'failure'):
                report(writer)

    def test_incomplete_and_malformed_trace_rejected(self):
        original = traced(stalled())
        for mutate in (lambda row: row.update(overflow=True), lambda row: row.update(serverTick=3),
                       lambda row: row.update(cells='s' * 728), lambda row: row.update(cells='x' * 729),
                       lambda row: row['tasks'][STARTS].update(returned=6),
                       lambda row: row['tasks'][STARTS].update(completed=3),
                       lambda row: row['running'].update(x=120), lambda row: row['running'].update(ageMs=0),
                       lambda row: row['running'].update(frames=['a'] * 13), lambda row: row.pop('running')):
            writer = deepcopy(original)
            mutate(writer['setup']['generation']['snapshots'][-1])
            with self.assertRaises(ValueError):
                report(writer)

    def test_empty_task_window_preserved_without_inferring_work(self):
        writer = traced(stalled())
        for row in writer['setup']['generation']['snapshots']:
            row['tasks'].clear()
            row.pop('running')
        self.assertEqual(report(writer)['observedStages'], [])
        writer['setup']['generation']['radius'] += 1
        with self.assertRaisesRegex(ValueError, 'radii'):
            report(writer)
