# SPDX-License-Identifier: Apache-2.0
"""Synthetic server-stop observations. An exit never qualifies a missed crossing."""
from copy import deepcopy
import unittest

from prison_task_release import preview_work, task_release
from prison_spawn_status import released_drainage, released_passages

START = 'minecraft:structure_starts'


def reader():
    usage = dict(requests=64, matches=8, computed=130, reused=64, compared=1, differences=0,
                 promotions=1, avoided=16)
    totals = dict(entered=100, returned=97, completed=96, failed=0, threw=0)
    sample = dict(serverTick=117, tasks={START: totals},
                  running=dict(id=32, stage=START, x=-64, z=-85, plan=dict(number=1), fit=dict(number=1, cavities=usage)),
                  secondRunning=dict(id=82, stage=START, x=-69, z=-88, placement=dict(number=2)),
                  pending=dict(id=16, stage=START, x=-60, z=-86))
    calls = [
        dict(role='running', id=32, plan=1, fit=1, events=[
            dict(kind='fit', nanos=3, normal=True, cavities=dict(usage, requests=66)),
            dict(kind='plan', nanos=6, normal=True),
            dict(kind='returned', nanos=8), dict(kind='completed', nanos=9)]),
        dict(role='secondRunning', id=82, placement=2, events=[
            dict(kind='placement', nanos=3, normal=False),
            dict(kind='threw', nanos=4, type='java.lang.IllegalStateException')]),
        dict(role='pending', id=16, events=[dict(kind='failed', nanos=7, type='java.lang.RuntimeException')]),
        dict(role='otherRunning', id=95, stage=START, x=-64, z=-85, events=[dict(kind='returned', nanos=4)])]
    preview = dict(submission=4, x=-1051, z=-1297,
                   run=dict(startOffsetNanos=-5, endOffsetNanos=2, stateAtExit='CANCELLED'))
    search = dict(pending=dict(x=-1051, z=-1297))
    return dict(actualServerStopped=True, observations=[dict(why='return-failed', travel=dict(search=search))],
                preparation=[dict(ticksLeft=0, serverTick=117, previewStage='running', predictions=3)],
                arrivalTrace=dict(chunkX=-70, chunkZ=-86, closedAt=117, generation=dict(radius=16, snapshots=[sample])),
                taskRelease=[dict(serverTick=117, openedNanos=0, sampleNanos=10, elapsedNanos=10, calls=calls, lastPreview=preview)])


class TaskReleaseTest(unittest.TestCase):
    def test_drainage_proof_survives_release_without_double_counting_a_shared_fit(self):
        proof = reader()
        before = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']
        before['sinks'] = dict(entered=2, returned=1, cells=512, nanos=1, longestNanos=1, overlap=False,
                               drainage=dict(reads=256, hits=220, heightHits=50, compared=1, differences=0))
        event = proof['taskRelease'][0]['calls'][0]['events'][0]
        event['sinks'] = dict(before['sinks'], returned=2, nanos=2,
                              drainage=dict(reads=512, hits=258, heightHits=60, compared=2, differences=0))
        releases = task_release(proof)
        self.assertEqual([dict(task=32, fit=1, normal=True, grids=2, reads=512, hits=258, heightHits=60, compared=2,
                               differences=0, avoided=256)], released_drainage(releases + deepcopy(releases)))
        for change in (dict(hits=219, compared=1), dict(hits=480), dict(heightHits=49), dict(heightHits=89), dict(reads=511), dict(compared=1),
                       dict(hits=513), dict(differences=1), dict(hits=True), dict(extra=1)):
            bad = deepcopy(proof)
            bad['taskRelease'][0]['calls'][0]['events'][0]['sinks']['drainage'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                task_release(bad)
        del event['sinks']['drainage']
        with self.assertRaises(ValueError):
            task_release(proof)

    def test_drainage_window_counts_follow_the_same_fit_through_exit(self):
        proof = reader()
        before = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']
        before['sinks'] = dict(entered=2, returned=1, cells=512, nanos=1, longestNanos=1, overlap=False,
                               drainage=dict(reads=256, hits=220, heightHits=50, compared=1, differences=0,
                                             gained=20, lost=10))
        event = proof['taskRelease'][0]['calls'][0]['events'][0]
        event['sinks'] = dict(before['sinks'], returned=2, nanos=2,
                              drainage=dict(reads=512, hits=258, heightHits=60, compared=2, differences=0,
                                            gained=40, lost=25))
        # 243 hits in the previous layout would have cost one fresh comparison.
        final, = released_drainage(task_release(proof))
        self.assertEqual((final['priorHits'], final['avoidedDelta']), (243, 14))
        event['sinks']['drainage'].update(gained=20, lost=220)
        self.assertEqual(released_drainage(task_release(proof))[0]['avoidedDelta'], -200)
        # Only 38 hits and 218 misses since the deadline. Plausible lifetime
        # counters can still overstate gains or losses in that interval.
        for change in (dict(gained=19), dict(lost=9), dict(gained=59), dict(lost=229)):
            event['sinks']['drainage'].update(gained=40, lost=25)
            event['sinks']['drainage'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                task_release(proof)
        for key in ('gained', 'lost'):
            event['sinks']['drainage'].pop(key)
        with self.assertRaisesRegex(ValueError, 'changed drainage counters'):
            task_release(proof)

    def test_fit_sink_open_at_deadline_must_return_before_fit_exit(self):
        proof = reader()
        fit = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']
        fit['sinks'] = dict(entered=1, returned=0, cells=256, nanos=0, longestNanos=0, overlap=False)
        event = proof['taskRelease'][0]['calls'][0]['events'][0]
        with self.assertRaises(ValueError):
            task_release(proof)
        event['sinks'] = fit['sinks'].copy()
        with self.assertRaises(ValueError):
            task_release(proof)
        event['sinks'].update(returned=1, nanos=2, longestNanos=2)
        task_release(proof)
        event['sinks'].update(cells=300)
        with self.assertRaises(ValueError):
            task_release(proof)

    def test_river_support_progress_after_deadline_counts_the_same_fit_once(self):
        proof = reader()
        before = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        final = proof['taskRelease'][0]['calls'][0]['events'][0]['cavities']
        for sample in (before, final):
            sample.update(deepPromotions=1, extraAvoided=8, tailPromotions=1, tailAvoided=6,
                          hollow=8, bounded=4, freshCompared=1, freshDifferences=0, preparedColumns=6, passages=100,
                          chamberFirst=10, chamberStops=8, bFirst=39, noiseCalls=199, noiseSamples=1,
                          orderedCalls=2, originalCalls=2, supportColumns=5, supportCompared=1, supportDifferences=0,
                          supportRange=1400, supportScanned=112, supportComputed=60, supportReused=20)
        final.update(supportColumns=7, supportRange=2000, supportScanned=132, supportComputed=70, computed=140, preparedColumns=7)
        releases = task_release(proof)
        costs, = released_passages(releases + deepcopy(releases))
        self.assertEqual((costs['skippedHeightSlots'], costs['supportComputed']), (1868, 70))
        other = deepcopy(releases)
        other[0]['calls'][0]['events'][0]['cavities']['supportRange'] += 1
        with self.assertRaisesRegex(ValueError, 'contradictory passage'):
            released_passages(releases + other)
        for edit in (dict(supportColumns=8), dict(supportCompared=2), dict(supportComputed=71),
                     dict(supportReused=21), dict(supportRange=3193), dict(supportDifferences=1)):
            bad = deepcopy(proof)
            bad['taskRelease'][0]['calls'][0]['events'][0]['cavities'].update(edit)
            with self.subTest(edit=edit), self.assertRaises(ValueError):
                task_release(bad)

    def test_passage_cost_progress_after_deadline_can_include_regression(self):
        proof = reader()
        before = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        final = proof['taskRelease'][0]['calls'][0]['events'][0]['cavities']
        for sample in (before, final):
            sample.update(deepPromotions=1, extraAvoided=8, tailPromotions=1, tailAvoided=6,
                          hollow=8, bounded=4, freshCompared=1, freshDifferences=0, preparedColumns=6, passages=100,
                          chamberFirst=10, chamberStops=8, bFirst=39, noiseCalls=199, noiseSamples=1,
                          orderedCalls=2, originalCalls=2)
        final.update(computed=400, freshCompared=2, preparedColumns=8, passages=300, chamberFirst=44,
                     chamberStops=32, bFirst=123, noiseCalls=600, noiseSamples=2,
                     orderedCalls=5, originalCalls=4)
        releases = task_release(proof)
        costs, = released_passages(releases + deepcopy(releases))
        self.assertEqual((costs['sampledSavings'], costs['skippedPreparations']), (-1, 58))
        other = deepcopy(releases)
        other[0]['calls'][0]['events'][0]['cavities']['orderedCalls'] = 4
        with self.assertRaisesRegex(ValueError, 'contradictory passage'):
            released_passages(releases + other)
        for change in (dict(preparedColumns=6), dict(noiseSamples=1), dict(noiseCalls=560), dict(orderedCalls=6),
                       dict(bFirst=216), dict(chamberFirst=32)):
            bad = deepcopy(proof)
            bad['taskRelease'][0]['calls'][0]['events'][0]['cavities'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                task_release(bad)

    def test_delayed_fit_preserves_fresh_cavity_comparisons(self):
        proof = reader()
        before = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        final = proof['taskRelease'][0]['calls'][0]['events'][0]['cavities']
        for sample in (before, final):
            sample.update(deepPromotions=1, extraAvoided=8, tailPromotions=1, tailAvoided=6,
                          hollow=8, bounded=4, freshCompared=(sample['computed']+256)//257, freshDifferences=0)
        task_release(proof)
        for change in (dict(freshDifferences=1), dict(freshCompared=0), dict(bounded=3), dict(hollow=7)):
            bad = deepcopy(proof)
            bad['taskRelease'][0]['calls'][0]['events'][0]['cavities'].update(change)
            with self.assertRaises(ValueError):
                task_release(bad)

    def test_released_fit_inherits_eight_way_sample_and_cannot_invent_savings(self):
        proof = reader()
        before = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        before.update(deepPromotions=1, extraAvoided=8, tailPromotions=1, tailAvoided=6)
        final = proof['taskRelease'][0]['calls'][0]['events'][0]['cavities']
        final.update(deepPromotions=1, extraAvoided=8)
        with self.assertRaises(ValueError):
            task_release(proof)
        final.update(tailPromotions=1, tailAvoided=6)
        task_release(proof)
        for change in (dict(tailPromotions=2), dict(tailAvoided=7), dict(tailAvoided=5)):
            final.update(tailPromotions=1, tailAvoided=6)
            final.update(change)
            with self.assertRaises(ValueError):
                task_release(proof)
        final.update(matches=9, reused=66, avoided=18, extraAvoided=10, tailAvoided=8)
        task_release(proof)

    def test_final_fit_must_retain_the_same_four_way_comparison(self):
        proof = reader()
        before = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        before.update(deepPromotions=1, extraAvoided=8)
        final = proof['taskRelease'][0]['calls'][0]['events'][0]['cavities']
        with self.assertRaises(ValueError):
            task_release(proof)
        final.update(deepPromotions=1, extraAvoided=8)
        task_release(proof)
        for extra in (7, 9):
            final.update(extraAvoided=extra)
            with self.assertRaises(ValueError):
                task_release(proof)
        final.update(matches=9, reused=66, avoided=17)
        task_release(proof)

    def test_preview_work_binds_each_column_and_resets_between_submissions(self):
        usage = reader()['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        observations, ticks = [], []
        for i, x in enumerate((-1115, -1099)):
            column = dict(x=x, z=-1361)
            observations.append(dict(why='prediction', serverTick=17+i*3, travel=dict(search=dict(pending=column))))
            for j, stage in enumerate(('queued', 'running', 'returned')):
                work = dict(submission=i+1, **column)
                if i and j == 0:
                    work['previous'] = deepcopy(ticks[-1]['previewWork'])
                if j:
                    work['cavities'] = dict(usage, requests=64*j)
                ticks.append(dict(predictions=i, previewStage=stage, serverTick=17+i*3+j, previewWork=work))
        ticks.append(dict(ticks[-1], predictions=2, previewStage='idle', serverTick=23,
                          previewWork=deepcopy(ticks[-1]['previewWork'])))
        proof = dict(observations=observations, preparation=ticks)
        preview_work(dict(proof, recontact=deepcopy(proof)), required=True)
        for i, mutate in (
            (1, lambda work: work.update(x=-1099)),
            (1, lambda work: work.update(submission=2)),
            (1, lambda work: work.pop('cavities')),
            (2, lambda work: work['cavities'].update(requests=63)),
            (3, lambda work: work.pop('previous')),
            (3, lambda work: work['previous'].update(submission=2)),
            (3, lambda work: work['previous']['cavities'].update(requests=132)),
            (3, lambda work: work['previous']['cavities'].update(differences=1)),
            (4, lambda work: work['cavities'].update(differences=1)),
            (5, lambda work: work['cavities'].update(compared=0)),
            (6, lambda work: work['cavities'].update(requests=129)),
        ):
            bad = deepcopy(proof)
            mutate(bad['preparation'][i]['previewWork'])
            with self.assertRaises(ValueError):
                preview_work(bad)

    def test_only_bounded_running_provider_stacks_belong_to_the_sample(self):
        boundary = 'design.inherent.skyweavecompat.terrain.FitCavities.duringPreview'
        usage = reader()['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        stack = dict(frames=['noise'] * 12, callers=['owner'] * 15 + [boundary], omitted=18)
        work = dict(submission=1, x=-1115, z=-1361, cavities=usage, providerStack=stack)
        row = dict(predictions=0, previewStage='running', ticksLeft=100, previewWork=work, serverTick=17)
        search = dict(pending=dict(x=-1115, z=-1361))
        proof = dict(observations=[dict(why='prediction', serverTick=17, travel=dict(search=search))],
                     preparation=[row])
        preview_work(proof)
        for change in (dict(omitted=-1), dict(callers=[boundary]), dict(frames=[boundary] * 12),
                       dict(callers=['executor'] * 16), dict(frames=['noise'] * 13)):
            work['providerStack'] = dict(stack, **change)
            with self.assertRaises(ValueError):
                preview_work(proof)
        work['providerStack'] = dict(frames=['owner', boundary], callers=[], omitted=0)
        preview_work(proof)
        row['ticksLeft'] = 99
        with self.assertRaisesRegex(ValueError, 'misplaced'):
            preview_work(proof)
        row.update(ticksLeft=100, previewStage='returned')
        with self.assertRaisesRegex(ValueError, 'misplaced'):
            preview_work(proof)

    def test_preview_cancellation_preserves_both_deadline_and_late_samples(self):
        proof = reader()
        work = dict(submission=4, x=-1051, z=-1297)
        usage = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        last = proof['preparation'][0]
        last['previewWork'] = dict(work, cavities=usage)
        run = proof['taskRelease'][0]['lastPreview']['run']
        run['cavities'] = dict(usage, requests=139, computed=200)
        result, = task_release(proof)
        self.assertEqual(result['lastPreview']['run']['cavities']['requests'], 139)
        self.assertEqual(last['previewWork']['cavities']['requests'], 64)
        for change in (dict(requests=63), dict(differences=1), dict(computed=129), dict(requests=64)):
            bad = deepcopy(proof)
            bad['taskRelease'][0]['lastPreview']['run']['cavities'].update(change)
            with self.assertRaises(ValueError):
                task_release(bad)
        del run['cavities']
        with self.assertRaisesRegex(ValueError, 'lost preview scope'):
            task_release(proof)
        last.update(previewStage='queued', previewWork=work)
        run.update(startOffsetNanos=1)
        self.assertEqual(task_release(proof)[0]['lastPreview']['atStop'], 'exited')

    def test_sink_counts_follow_one_call_across_timeout_and_finish_inside_runner(self):
        proof = reader()
        usage = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        last = proof['preparation'][0]
        counts = dict(entered=1, returned=0, cells=16384, nanos=0, longestNanos=0, overlap=False)
        last['previewWork'] = dict(submission=4, x=-1051, z=-1297, cavities=usage, sinks=counts)
        run = proof['taskRelease'][0]['lastPreview']['run']
        run.update(cavities=usage.copy(), sinks=dict(counts, returned=1, nanos=6, longestNanos=6))
        result, = task_release(proof)
        self.assertEqual(result['lastPreview']['run']['sinks']['nanos'], 6)
        for change in (dict(cells=16385), dict(overlap=True), dict(entered=True), dict(returned=0),
                       dict(entered=2), dict(nanos=8, longestNanos=8), dict(longestNanos=7)):
            bad = deepcopy(proof)
            bad['taskRelease'][0]['lastPreview']['run']['sinks'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                task_release(bad)
        bad = deepcopy(proof)
        grid = dict(reads=16384, hits=0, heightHits=0, compared=0, differences=0)
        bad['preparation'][0]['previewWork']['sinks']['drainage'] = grid
        bad['taskRelease'][0]['lastPreview']['run']['sinks']['drainage'] = grid
        with self.assertRaisesRegex(ValueError, 'outside a family fit'):
            task_release(bad)
        del run['sinks']
        with self.assertRaisesRegex(ValueError, 'changed sink'):
            task_release(proof)

    def test_sink_counts_reset_on_replacement_and_seal_with_the_completed_prediction(self):
        observations, ticks = [], []
        usage = reader()['arrivalTrace']['generation']['snapshots'][0]['running']['fit']['cavities']
        empty = dict(entered=0, returned=0, cells=0, nanos=0, longestNanos=0, overlap=False)
        active = dict(empty, entered=1, cells=16384)
        done = dict(active, returned=1, nanos=8, longestNanos=8)
        for i, x in enumerate((-1115, -1099)):
            column = dict(x=x, z=-1361)
            observations.append(dict(why='prediction', serverTick=i*3, travel=dict(search=dict(pending=column))))
            for j, stage in enumerate(('queued', 'running', 'returned')):
                work = dict(submission=i+1, **column, sinks=(empty,active,done)[j].copy())
                if i and not j:
                    work['previous'] = deepcopy(ticks[-1]['previewWork'])
                if j:
                    work['cavities'] = usage.copy()
                ticks.append(dict(predictions=i, previewStage=stage, serverTick=i*3+j, previewWork=work))
        proof = dict(observations=observations, preparation=ticks)
        clock = dict(column=dict(x=-1115, z=-1361), providerNanos=7)
        observations[-1]['travel']['search']['predictions'] = [clock]
        with self.assertRaisesRegex(ValueError, 'sink duration exceeds provider'):
            preview_work(proof, sinks=True)
        clock['providerNanos'] = 8
        preview_work(proof, sinks=True)
        for i, change in ((0, lambda w: w.update(sinks=active)),
                          (1, lambda w: w.pop('sinks')),
                          (2, lambda w: w.update(sinks=active)),
                          (3, lambda w: w['previous'].pop('sinks')),
                          (3, lambda w: w['previous'].update(sinks=dict(done, entered=2, returned=2, cells=32768))),
                          (5, lambda w: w['sinks'].update(returned=2))):
            bad = deepcopy(proof)
            change(bad['preparation'][i]['previewWork'])
            with self.subTest(i=i), self.assertRaises(ValueError):
                preview_work(bad, sinks=True)

    def test_distinct_results_and_partial_fit(self):
        proof = reader()
        original = deepcopy(proof)
        result, = task_release(proof)
        self.assertEqual(['completed', 'threw', 'failed', 'returned'], [c['atStop'] for c in result['calls']])
        self.assertEqual(result['lastPreview']['atStop'], 'exited')
        self.assertEqual(original, proof)
        proof['taskRelease'][0]['calls'][0]['events'] = []
        proof['taskRelease'][0]['lastPreview']['run'] = dict(startOffsetNanos=-5)
        result, = task_release(proof)
        self.assertEqual(result['lastPreview']['atStop'], 'open')
        self.assertEqual(result['calls'][0]['openOperations'], ['fit', 'plan'])
        self.assertEqual(result['calls'][0]['atStop'], 'running')

    def test_unstarted_submission_and_empty_terrain(self):
        proof = reader()
        proof['preparation'][0]['previewStage'] = 'queued'
        proof['arrivalTrace']['generation']['snapshots'] = [dict(tasks={}, serverTick=117)]
        proof['taskRelease'][0]['calls'] = []
        proof['taskRelease'][0]['lastPreview']['run'] = {}
        result, = task_release(proof)
        self.assertEqual(result['lastPreview']['atStop'], 'unobserved')
        self.assertEqual(result['calls'], [])

    def test_bound_preserves_open_count(self):
        proof = reader()
        sample = proof['arrivalTrace']['generation']['snapshots'][0]
        sample['tasks'][START]['entered'] += 100
        calls = proof['taskRelease'][0]['calls']
        calls.extend(dict(calls[-1], id=i) for i in range(100, 112))
        self.assertEqual(task_release(proof)[0]['omitted'], 88)
        calls.pop()
        with self.assertRaises(ValueError):
            task_release(proof)

    def test_missing_deadline_and_old_reader(self):
        proof = reader()
        proof['actualServerStopped'] = False
        with self.assertRaises(ValueError):
            task_release(proof)
        del proof['taskRelease']
        proof['actualServerStopped'] = True
        self.assertIsNone(task_release(proof))
        with self.assertRaises(ValueError):
            task_release(proof, required=True)
        proof['preparation'][0]['ticksLeft'] = 10
        self.assertEqual(task_release(proof, required=True), [])

    def test_fit_completed_between_contacts_agrees_even_if_retry_does_not_expire(self):
        proof = reader()
        fit = proof['arrivalTrace']['generation']['snapshots'][0]['running']['fit']
        fit['sinks'] = dict(entered=1, returned=0, cells=256, nanos=0, longestNanos=0, overlap=False)
        event = proof['taskRelease'][0]['calls'][0]['events'][0]
        event['sinks'] = dict(fit['sinks'], returned=1, nanos=2, longestNanos=2)
        record = dict(number=1, task=32, cavities=event['cavities'], sinks=event['sinks'])
        proof['recontact'] = dict(preparation=[dict(ticksLeft=25)],
                                  arrivalTrace=dict(generation=dict(snapshots=[
                                      dict(fits=dict(longest=record)), dict(fits=dict(longest=dict(number=3)))])))
        task_release(proof)
        for change in (dict(task=33), dict(cavities=dict(event['cavities'], requests=67)),
                       dict(sinks=dict(event['sinks'], cells=512))):
            altered = deepcopy(proof)
            altered['recontact']['arrivalTrace']['generation']['snapshots'][0]['fits']['longest'].update(change)
            with self.assertRaisesRegex(ValueError, 'completed fit disagrees'):
                task_release(altered)
        proof['taskRelease'][0]['calls'][0]['events'].clear()
        with self.assertRaisesRegex(ValueError, 'completed fit disagrees'):
            task_release(proof)

    def test_same_task_on_both_deadlines(self):
        proof = reader()
        retry = reader()
        retry['arrivalTrace']['closedAt'] = retry['preparation'][0]['serverTick'] = 245
        sample = retry['arrivalTrace']['generation']['snapshots'][0]
        sample['serverTick'] = 245
        second = retry.pop('taskRelease')[0]
        proof['taskRelease'][0]['elapsedNanos'] += 20
        for call in proof['taskRelease'][0]['calls']:
            for event in call['events']:
                event['nanos'] += 20
        second.update(serverTick=245, openedNanos=15, sampleNanos=30)
        proof['recontact'] = retry
        proof['taskRelease'].append(second)
        # Another family in the same request. Its final usage can differ.
        sample['running']['fit']['number'] = second['calls'][0]['fit'] = 11
        second['calls'][0]['events'][0]['cavities']['requests'] = 99
        self.assertEqual(task_release(proof)[0]['previewExitFromRetryOpenNanos'], -3)
        proof['taskRelease'][0]['lastPreview']['run']['endOffsetNanos'] = 16
        with self.assertRaisesRegex(ValueError, 'overlapping'):
            task_release(proof)
        proof['taskRelease'][0]['lastPreview']['run']['endOffsetNanos'] = 2
        sample['running']['fit']['number'] = second['calls'][0]['fit'] = 1
        with self.assertRaisesRegex(ValueError, 'changed exit'):
            task_release(proof)
        second['calls'][0]['events'][0]['cavities']['requests'] = 66
        second['calls'][0]['events'].pop()
        with self.assertRaisesRegex(ValueError, 'contradictory'):
            task_release(proof)

    def test_changed_sample_or_unordered_release(self):
        for change in (
            lambda r: r.update(serverTick=245),
            lambda r: r.update(elapsedNanos=8),
            lambda r: r['calls'][0].update(id=31),
            lambda r: r['calls'][0].update(plan=2),
            lambda r: r['calls'][0]['events'].pop(0),
            lambda r: r['calls'][0]['events'].pop(2),
            lambda r: r['calls'][0]['events'][1].update(nanos=1),
            lambda r: r['calls'][0]['events'][0]['cavities'].update(requests=63),
            lambda r: r['calls'][0]['events'][0]['cavities'].update(differences=1),
            lambda r: r['calls'][1]['events'][1].pop('type'),
            lambda r: r['calls'][2]['events'].append(dict(kind='completed', nanos=9)),
            lambda r: r['calls'][3].update(stage='minecraft:noise'),
            lambda r: r['calls'][3].update(id=82),
            lambda r: r['calls'][3].update(role='otherPending'),
            lambda r: r['calls'][3].update(x=-12),
            lambda r: r['lastPreview'].update(submission=3),
            lambda r: r['lastPreview'].update(z=-1296),
            lambda r: r['lastPreview']['run'].update(endOffsetNanos=-2),
            lambda r: r['lastPreview']['run'].update(startOffsetNanos=1),
            lambda r: r['lastPreview']['run'].pop('stateAtExit'),
        ):
            proof = reader()
            change(proof['taskRelease'][0])
            with self.subTest(line=change.__code__.co_firstlineno), self.assertRaises(ValueError):
                task_release(proof)
