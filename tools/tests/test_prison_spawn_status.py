# SPDX-License-Identifier: Apache-2.0
"""Synthetic status packet and cold landing evidence."""
import json
import unittest

import prison_spawn_status as control
from test_prison_landing_race import search


def pair():
    c = control
    common = dict(scenario=c.SCENARIO, profile=c.PROFILE, acceptedMain=c.MAIN, world='w', session='s',
                  first='a', second='b', entry='prison enter court -140 73 -171')
    marker = dict(common, pid=12, exit=c.packed(c.EXIT), approach=c.packed(c.APPROACH), waiting=c.packed(c.WAITING))
    spawn, landing = '-832, 340, -896', '-1051, 408, -1297'
    reports = []
    for reading in (False, True):
        ticks = [1, 16, 46] if reading else [1, 31, 56, 71, 75, 93]
        phases = (c.READ if reading else c.WRITE).split()
        checks = (['spawn-facts-before-login', 'matching-writer-new-process', 'one-spawn-return',
                   'arrived-at-approved-column', 'supported-main-landing-PrisonVisit', 'stable-spawn-return']
                  if reading else ['unused-writer-ledger', 'earned-at-spawn-PrisonVisit',
                                   'earned-at-spawn-PrisonDiscover', 'ordinary-cancel-after-discovery',
                                   'no-held-retry-after-cancel', 'cancel-release-preserved-both-visits',
                                   'readable-spawn-marker'])
        checks.extend(c.COMMON)
        replies = ['eligible'] if reading else ['away', 'visited', 'preparing', 'held', 'eligible']
        rows = []
        report = dict(common, pid=15 if reading else 12, mode='read' if reading else 'write', passed=True,
                      pinned=True, constructionVersion=7, returnHeight=73, regions=2, skyweave_compat='0.56.0',
                      skyweave_prison='0.2.0', actualServerStopped=True, remainingPlayers=0,
                      exit=c.EXIT, approach=c.APPROACH, waiting=c.WAITING, phase=phases[-1],
                      trace=[f'{t} {p}' for p, t in zip(phases, ticks)], tick=66 if reading else 101,
                      statusReplies=replies, peerReplies=[], checks=checks, observations=rows,
                      milestones=[dict(name='login-'+name, tick=1, serverTick=1, elapsedMs=i, players=i)
                                  for i, name in enumerate(('visitor', 'discoverer'))])
        reports.append(report)

        def row(why, phase, tick, actor=c.FIRST, **fields):
            world = actor == c.SECOND or phase in ('SPAWN_VISIT', 'SPAWN_ENTRY', 'SPAWN_LANDED')
            at = spawn if world else c.APPROACH
            data = dict(phase=phase, tick=tick, serverTick=tick, actor=actor, why=why, alive=True, removed=False,
                        spectator=False, operator=False, visited=reading or tick >= 31, transfers=0,
                        discovered=actor == c.FIRST and (reading or tick > 71),
                        dimension=c.WORLD if world else c.PRISON, loadedExit=not world, block=at,
                        travel=dict(pending=False, activeTrips=0, contact=''))
            data.update(fields)
            rows.append(data)
            return data

        for phase, t in zip(phases, ticks):
            row('phase', phase, t)
            row('phase', phase, t, c.SECOND)
        if reading:
            row('ask-status', 'BESIDE', 16, expectedReply='eligible')
            state = dict(pending=True, contact=c.EXIT, outcome='event', destination=landing,
                         activeTrips=1, readiness='ready', ticksLeft=71, search=search())
            row('teleport-event', 'SPAWN_RETURN', 46, travel=state, block=c.EXIT,
                destinationState=dict(feet=landing, visible=True, entitiesLoaded=True, dimension=c.WORLD,
                                      chunkX=-66, chunkZ=-82, entityTicking=False),
                target='-1050.5 408.0 -1296.5', alreadyCancelled=False)
            row('landing', 'SPAWN_RETURN', 46, block=landing, dimension=c.WORLD,
                travel=dict(outcome='arrived', search=search(), pending=False))
        else:
            for actor in (c.FIRST, c.SECOND):
                row('spawn-sampled', 'SPAWN_VISIT', 31, actor, mainCenterLoaded=False,
                    queue=dict(samples=3, batches=2, cells=18, peakQueue=1, refused=0))
            row('ask-status', 'SPAWN_VISIT', 31, expectedReply='away')
            row('ask-status', 'BESIDE', 71, expectedReply='visited')
            row('ask-status', 'CANCEL_PENDING', 73, expectedReply='preparing', block=c.EXIT,
                travel=dict(pending=True, contact=c.EXIT, ticksLeft=99))
            row('ask-status', 'CANCEL_HELD', 78, expectedReply='held', block=c.EXIT,
                travel=dict(pending=False, contact=c.EXIT, outcome='cancelled'))
            row('ask-status', 'CANCEL_RELEASE', 96, expectedReply='eligible')
        row('status-complete', phases[-1], report['tick'], cancelled=int(not reading), arrived=1,
            preparing=1 if reading else 2, transfers=int(reading), block=landing if reading else c.APPROACH,
            messages='['+', '.join('skyweave_prison.status.'+key for key in replies)+']')
        row('status-complete', phases[-1], report['tick'], c.SECOND, messages='[]')
    return *reports, marker


def cold_pair():
    c = control
    writer, reader, marker = pair()
    hints = [dict(column=dict(x=x, z=z), dry=x == -1051) for x, z in
             [(-1115, -1361), (-1099, -1361), (-1115, -1329), (-1051, -1297)]]
    far = hints[-1]['column']
    for report, phase in [(writer, 'CANCEL_PENDING'), (reader, 'SPAWN_RETURN')]:
        start = c.actors(report, phase)[0]
        start['mainCenterLoaded'] = False
        for age in range(1, 5):
            prepared = age == 4
            sample = dict(priority=hints[:age], chunks=int(prepared), centers=[far] if prepared else [],
                          batches=age, previews=age, originalSize=33, original={}, total={}, maxBatchSize=0,
                          examined=0, feetY=0)
            state = dict(pending=True, activeTrips=1, contact=c.EXIT, ticksLeft=101-age, search=sample,
                         policy=dict(additionalChunks=3, reach=64), readiness='loading' if prepared else 'previewing',
                         destination='-1051, 375, -1297' if prepared else '')
            row = dict(start, why='priority', tick=start['tick']+age, serverTick=start['serverTick']+age,
                       discovered=True, visited=True, block=c.EXIT, travel=state)
            report['observations'].append(row)
        if report is writer:
            held = c.actors(writer, 'CANCEL_HELD')[0]
            held['travel'].update(search=sample, outcome='cancelled')
            c.rows(writer, 'ask-status')[3]['travel']['search'] = sample
        else:
            for why in ('teleport-event', 'landing'):
                c.rows(reader, why)[0]['travel']['search'].update(
                    priority=hints, previews=4, centers=[far], chunks=1, examined=1, original={},
                    total=dict(READY=1), batches=5, maxBatchSize=1, totalNanos=140)
    return writer, reader, marker


def worker_pair(cancel_in_flight=False):
    c = control
    writer, reader, marker = cold_pair()
    for report, phase in ((writer, 'CANCEL_PENDING'), (reader, 'SPAWN_RETURN')):
        start = c.actors(report, phase)[0]
        previous = c.rows(report, 'priority')
        report['observations'] = [r for r in report['observations'] if r['why'] != 'priority']
        hints = previous[-1]['travel']['search']['priority']
        samples = [dict(hint, queueNanos=27, providerNanos=35) for hint in hints]
        age = 0
        for i, row in enumerate(previous):
            if report is writer and i >= 2:
                break
            for submit in (True, False):
                age += 3 if not submit and (i == 2 or cancel_in_flight and i == 1) else 1
                if report is writer and age > 4:
                    break
                done = i if submit else i+1
                search = dict(row['travel']['search'], priority=hints[:done], predictions=samples[:done])
                requests = []
                if submit:
                    search.update(pending=hints[i]['column'], chunks=0, centers=[])
                if search['chunks']:
                    requests.append(dict(phase='queued', started=-1, returned=-1, settled=-1))
                state = dict(row['travel'], search=search, requests=requests, ticksLeft=101-age)
                if submit:
                    state.update(destination='', readiness='previewing')
                report['observations'].append(dict(row, why='prediction', tick=start['tick']+age,
                                                   serverTick=start['serverTick']+age, travel=state))
        if report is writer:
            c.actors(writer, 'CANCEL_HELD')[0]['travel'].update(search=search, requests=[])
            c.rows(writer, 'ask-status')[3]['travel']['search'] = search
        else:
            for why in ('teleport-event', 'landing'):
                c.rows(reader, why)[0]['travel']['search'].update(predictions=samples)
            c.rows(reader, 'teleport-event')[0]['travel']['requests'] = [
                dict(phase='full', started=100, returned=203, settled=7700)]
        report['preparation'] = []
        pending = {r['serverTick']: r['travel'] for r in c.rows(report, 'prediction')}
        for age in range(1, 5 if report is writer else 30):
            tick = start['serverTick']+age
            if tick in pending:
                snapshot = pending[tick]
            cursor = snapshot['search']
            report['preparation'].append(dict(serverTick=tick, elapsedMs=age*50, ticksLeft=101-age,
                                              previewStage='running' if cursor.get('pending') else 'idle',
                                              readiness=snapshot['readiness'], requests=snapshot['requests'],
                                              chunks=cursor['chunks'], predictions=len(cursor['predictions']),
                                              examined=0))
    return writer, reader, marker


def window_pair():
    writer, reader, marker = worker_pair(True)
    for report in (writer, reader):
        for row in control.rows(report, 'prediction'):
            row['travel']['ticketRadius'] = row['travel']['search']['chunks']
        for row in report['preparation']:
            row['ticketRadius'] = int(row['chunks'] > 0)
            if row['chunks']:
                row['arrival'] = dict(chunkX=-66, chunkZ=-82, cells='-'*25, center='absent',
                                      visibleMask=0, entityMask=0)
    control.actors(writer, 'CANCEL_HELD')[0]['travel']['ticketRadius'] = 0
    control.rows(reader, 'landing')[0]['travel']['ticketRadius'] = 0
    event, = control.rows(reader, 'teleport-event')
    event['travel']['ticketRadius'] = 1
    pending = dict(chunkX=-66, chunkZ=-82, cells='b'*25, center='minecraft:biomes',
                   ticketLevel=32, fullStatus='BLOCK_TICKING', fullFuture='pending',
                   blockFuture='pending', entityFuture='unavailable', visibleMask=0, entityMask=0)
    reader['preparation'][-1].update(arrival=pending,
                                     requests=[dict(phase='native', started=100, returned=203, settled=-1)])
    event.update(ticketRadius=1, arrival=dict(pending, cells='n'*12+'f'+'n'*12, center='minecraft:full',
                                              fullFuture='available', visibleMask=4096, entityMask=4096))
    return writer, reader, marker


def trace_pair(timeout=False):
    writer, reader, marker = window_pair()
    marker['arrivalTrace'] = True
    if timeout:
        reader.update(passed=False, phase='SPAWN_TIMEOUT', tick=136, statusReplies=['eligible', 'held_timeout'])
        reader['trace'][-1] = '118 SPAWN_TIMEOUT'
        reader['checks'] = [c for c in reader['checks'] if c in control.COMMON
                            or c in ('spawn-facts-before-login', 'matching-writer-new-process')]
        reader['checks'].extend(['original-return-deadline', 'no-held-retry-after-timeout'])
        samples = reader['preparation']
        samples.extend(dict(samples[-1], serverTick=t, elapsedMs=50*(t-16), ticksLeft=117-t)
                       for t in range(46, 118))
        event, = control.rows(reader, 'teleport-event')
        end = dict(event, why='return-failed', tick=118, serverTick=118, transfers=0, returnTimeouts=1,
                   preparing=1, arrived=0, block=control.EXIT, dimension=control.PRISON,
                   travel=dict(event['travel'], outcome='timeout', ticketRadius=0, pending=False, activeTrips=0,
                               ticksLeft=0, requests=[], destination='', readiness='idle'))
        end['travel']['search'] = dict(end['travel']['search'], total={}, examined=0, feetY=0,
                                       maxBatchSize=0, batches=4, selected=None)
        _, peer = control.rows(reader, 'status-complete')
        reader['observations'] = [row for row in reader['observations'] if row['tick'] < 46] + [
            end, dict(end, phase='SPAWN_TIMEOUT', tick=121, serverTick=121, why='ask-status', expectedReply='held_timeout'),
            dict(end, phase='SPAWN_TIMEOUT', tick=136, serverTick=136, why='status-complete'),
            dict(peer, phase='SPAWN_TIMEOUT', tick=136, serverTick=136, returnTimeouts=0)]
    for report in (writer, reader):
        report['checks'].append('arrival-trace-only')
        ticks = [71, 72, 75] if report is writer else [16, 17, 27, 28, 37] + (
            list(range(47, 118, 10)) if timeout else [46])
        rows = [dict(serverTick=t, cells='s'*(33*33), tasks={}, slowestReturn={}, overflow=False) for t in ticks]
        generation = dict(referenceRadius=8, fullRadius=11, radius=16, runningLimit=2, snapshots=rows)
        report['arrivalTrace'] = dict(chunkX=-70, chunkZ=-86, reach=64, closedAt=ticks[-1], generation=generation)
    return writer, reader, marker


def recontact_pair():
    c = control
    writer, reader, marker = trace_pair(timeout=True)
    _, source, _ = window_pair()
    reader.update(coldFailure='timeout', phase='RETRY_LANDED', tick=184)
    reader['trace'] += ['136 RETRY_RELEASE', '144 RETRY_RETURN', '164 RETRY_LANDED']
    reader['checks'] += ['explicit-recontact-reader', 'uninspected-dry-area-at-timeout',
                         'fresh-approach-after-timeout', 'one-fresh-contact-return', 'arrived-at-approved-column',
                         'supported-main-landing-PrisonVisit', 'stable-fresh-contact-return']
    trial = dict(outcome='arrived', statusReplies=['eligible', 'held_timeout', 'eligible'], peerReplies=[],
                 preparation=[], observations=[])
    reader['recontact'] = trial
    rows = trial['observations']
    for phase, tick in [('RETRY_RELEASE', 136), ('RETRY_RETURN', 144), ('RETRY_LANDED', 164)]:
        for original in c.actors(source, 'SPAWN_LANDED' if tick == 164 else 'SPAWN_RETURN'):
            row = dict(original, tick=tick, serverTick=tick, phase=phase)
            row['travel'].update(requests=[], ticketRadius=0)
            if row['actor'] == c.FIRST:
                row.update(returnTimeouts=1, preparing=1)
                if tick == 144:
                    row.update(block=c.EXIT)
                if tick == 136:
                    rows.append(dict(row, why='ask-status', tick=139, serverTick=139, expectedReply='eligible'))
            rows.append(row)
    # The first three wet predictions no longer precede the dry one.
    for original in source['preparation'][10:]:
        trial['preparation'].append(dict(original, serverTick=original['serverTick']+118,
                                         predictions=original['predictions']-3, ticksLeft=original['ticksLeft']+10))
    for original in c.rows(source, 'prediction')[-2:] + c.rows(source, 'teleport-event') + c.rows(source, 'landing'):
        tick = original['tick']+118
        state = original['travel']
        old = state['search']
        search = dict(old, priority=old['priority'][3:], predictions=old['predictions'][3:],
                      previews=1, batches=old['batches']-3, totalNanos=70)
        rows.append(dict(original, phase='RETRY_RETURN', tick=tick, serverTick=tick, returnTimeouts=1, preparing=2,
                         travel=dict(state, search=search, ticksLeft=state.get('ticksLeft', -10)+10)))
    for original in c.rows(source, 'status-complete'):
        row = dict(original, phase='RETRY_LANDED', tick=184, serverTick=184,
                   returnTimeouts=int(original['actor'] == c.FIRST), preparing=2)
        if original['actor'] == c.FIRST:
            row['travel'].update(outcome='arrived', requests=[], ticketRadius=0,
                                 search=c.rows(trial, 'landing')[0]['travel']['search'])
        rows.append(row)
    return writer, reader, marker


def on_miss_pair(factory=trace_pair):
    writer, reader, marker = factory()
    marker['previewDispatch'] = 'on-miss'
    for report in (writer, reader):
        report['previewDispatch'] = 'on-miss'
        for snapshot in report['arrivalTrace']['generation']['snapshots']:
            snapshot['placements'] = dict(entered=0, finished=0)
        samples = {s['serverTick']: s for s in report['preparation']}
        rows = control.rows(report, 'prediction')
        # Move each later submission to its predecessor's result tick.
        # Leave the return ticks alone to model a slow worker.
        for answer, successor in zip(rows[1::2], rows[2::2]):
            answer['travel']['search'] = successor['travel']['search']
            samples[answer['serverTick']]['previewStage'] = 'running'
            report['observations'].remove(successor)
    if 'recontact' in reader:
        first = reader['arrivalTrace']
        prior = first['generation']['snapshots'][-1]
        snapshots = [dict(prior, serverTick=tick) for tick in (144, 145, 146, 155, 164)]
        reader['recontact']['arrivalTrace'] = dict(first, closedAt=164,
                                                   generation=dict(first['generation'], snapshots=snapshots))
    return writer, reader, marker


class PersonalCancellation(unittest.TestCase):
    @staticmethod
    def trial():
        writer, reader, marker = pair()
        for doc in (writer, reader, marker):
            doc['cancelControl'] = 'personal-v1'
        writer['checks'].extend(['peer-cancel-left-owner-pending', 'private-idle-and-owner-cancel-packets'])
        pending, held = control.rows(writer, 'ask-status')[2:4]
        retired, witness = control.actors(writer, 'CANCEL_HELD')
        final, other = control.rows(writer, 'status-complete')
        prefix = ['status.away', 'travel.preparing', 'travel.arrived', 'status.visited', 'travel.preparing',
                  'status.preparing']

        def packets(keys):
            return '[' + ', '.join('skyweave_prison.' + k for k in keys) + ']'

        witness['messages'] = other['messages'] = packets(['travel.no_pending'])
        final['messages'] = packets(prefix + ['travel.cancelled', 'travel.no_pending', 'status.held', 'status.eligible'])
        live = dict(pending['travel'], outcome='preparing', activeTrips=1, ticketRadius=0, search={'examined': 0},
                    policy=dict(reach=64, additionalChunks=3), destination='', requests=[])
        end = dict(live, outcome='cancelled', activeTrips=0, pending=False, ticksLeft=0)
        pending['travel'] = live
        retired['travel'] = held['travel'] = end
        commands = [
            dict(witness, phase='CANCEL_PENDING', tick=73, serverTick=73, messages='[]',
                 travel=dict(pending=False, activeTrips=1), ownerBefore=live, ownerAfter=live, result=0),
            dict(pending, tick=75, serverTick=75, travel=end, messages=packets(prefix),
                 ownerBefore=dict(live, ticksLeft=97), ownerAfter=end, result=1),
            dict(held, messages=packets(prefix + ['travel.cancelled']), ownerBefore=end, ownerAfter=end, result=0)]
        writer['observations'].extend(dict(r, why='cancel-command') for r in commands)
        return json.loads(json.dumps([writer, reader, marker]))

    def test_current_cancel_packets_distinguish_entry_and_personal_return(self):
        writer, _, _ = self.trial()
        writer.update(skyweave_compat='0.59.0-prison-dev.5', skyweave_prison='0.2.2-prison-dev.5',
                      preparationTicks=600)
        control.actors(writer, 'CANCEL_PENDING')[0]['mainCenterLoaded'] = False
        control.rows(writer, 'cancel-command')[1]['ownerBefore']['ticksLeft'] = 597
        for row in writer['observations']:
            if 'messages' in row:
                row['messages'] = (row['messages'].replace('status.away', 'status.idle')
                                   .replace('travel.preparing', 'travel.entering', 1)
                                   .replace('travel.arrived', 'travel.entered')
                                   .replace('travel.no_pending', 'travel.idle'))
        control.personal_cancellation(writer)
        control.rows(writer, 'cancel-command')[1]['messages'] = '[]'
        with self.assertRaisesRegex(ValueError, 'incorrect private'):
            control.personal_cancellation(writer)

    def test_peer_owner_and_repeat_cancel_on_the_same_held_contact(self):
        writer, reader, marker = self.trial()
        self.assertTrue(control.cancel_protocol(writer, marker, reader, required=True))
        control.validate(writer, reader, marker)
        legacy, _, old = pair()
        with self.assertRaisesRegex(ValueError, 'missing personal'):
            control.cancel_protocol(legacy, old, required=True)

    def test_mixed_observers_missing_peer_and_second_success_are_rejected(self):
        for edit in (
                lambda w, r, m, commands: r.pop('cancelControl'),
                lambda w, r, m, commands: m.pop('cancelControl'),
                lambda w, r, m, commands: w['observations'].remove(commands[0]),
                lambda w, r, m, commands: commands[0].update(actor=control.FIRST),
                lambda w, r, m, commands: commands[0]['ownerAfter'].update(ticksLeft=98),
                lambda w, r, m, commands: commands[1].update(result=True),
                lambda w, r, m, commands: commands[1]['ownerBefore'].update(pending=False),
                lambda w, r, m, commands: commands[1]['ownerAfter'].update(requests=[{}]),
                lambda w, r, m, commands: commands[2].update(result=1),
                lambda w, r, m, commands: commands[2].update(tick=79),
                lambda w, r, m, commands: commands[2]['ownerAfter']['search'].update(examined=1),
                lambda w, r, m, commands: commands[2].update(messages='[]'),
                lambda w, r, m, commands: control.rows(w, 'status-complete')[1].update(
                    messages='[skyweave_prison.travel.cancelled]')):
            writer, reader, marker = self.trial()
            edit(writer, reader, marker, control.rows(writer, 'cancel-command'))
            with self.subTest(line=edit.__code__.co_firstlineno), self.assertRaises(ValueError):
                control.validate(writer, reader, marker)


class PreviewDispatch(unittest.TestCase):
    @staticmethod
    def measured_pair():
        w, r, m = on_miss_pair()
        empty = dict(requests=0, matches=0, computed=0, reused=0, compared=0, differences=0,
                     promotions=0, avoided=0)
        final = dict(empty, requests=2, matches=1, computed=97, reused=97, compared=1)
        for report in (w, r, m):
            report['previewSteps'] = 'operations-v1'
        for report in (w, r):
            for sample in report['arrivalTrace']['generation']['snapshots']:
                sample.update(plans=dict(entered=0, finished=0),
                              fits=dict(entered=0, finished=0, measured=0, cavities=empty))
            submitted = control.rows(report, 'prediction')
            for row in report['preparation']:
                running = row['previewStage'] == 'running'
                if running:
                    row['providerStep'] = 'OWNER'
                n = row['predictions'] + int(running)
                current = submitted[n-1]
                work = dict(submission=n, **current['travel']['search']['pending'],
                            cavities=empty if running else final)
                if n > 1 and current['serverTick'] == row['serverTick']:
                    work['previous'] = dict(submission=n-1, **submitted[n-2]['travel']['search']['pending'],
                                            cavities=final.copy())
                row['previewWork'] = work
        return {'writer': w, 'reader': r, 'marker': m}

    def test_cold_exterior_cli_requires_independent_completed_results_and_empty_work(self):
        from contextlib import redirect_stderr, redirect_stdout
        from io import StringIO
        from unittest.mock import patch
        docs = self.measured_pair()
        for report in (docs['writer'], docs['reader']):
            for snapshot in report['arrivalTrace']['generation']['snapshots']:
                fits = snapshot['fits']
                fits['cavities'] = dict(fits['cavities'], deepPromotions=0, extraAvoided=0)
            for row in control.rows(report, 'prediction'):
                for answer in row['travel']['search']['predictions']:
                    answer['lastStep'] = 'EXTERIOR'
            for sample in report['preparation']:
                if sample['previewStage'] == 'running':
                    sample['providerStep'] = 'EXTERIOR'
                work = sample['previewWork']
                for job in (work, work.get('previous')):
                    if job:
                        job['cavities'] = dict.fromkeys(job['cavities'], 0)
                        job['sinks'] = dict(entered=0, returned=0, cells=0, nanos=0, longestNanos=0, overlap=False)
        args = ['prison_spawn_status.py', 'writer', 'marker', '--reader', 'reader',
                '--require-exterior', '--require-four-way', '--require-arrival-trace']
        with (patch('sys.argv', args), redirect_stdout(StringIO()), redirect_stderr(StringIO()) as error,
              patch.object(control.Path, 'read_bytes', lambda p: json.dumps(docs[str(p)]).encode())):
            control.main()
            previous = docs['reader']['preparation'][1]['previewWork']['previous']
            previous['sinks'].update(entered=1, returned=1, cells=65536, nanos=1, longestNanos=1)
            with self.assertRaises(SystemExit) as status:
                control.main()
            self.assertEqual(status.exception.code, 2)
            self.assertIn('terrain generation observed during exterior preview', error.getvalue())

    def test_cold_crossing_requires_independent_preview_and_fit_observations(self):
        from contextlib import redirect_stderr, redirect_stdout
        from io import StringIO
        from unittest.mock import patch
        docs = self.measured_pair()
        r = docs['reader']
        args = ['prison_spawn_status.py', 'writer', 'marker', '--reader', 'reader',
                '--require-preview-cavities', '--require-arrival-trace']
        with (patch('sys.argv', args), redirect_stdout(StringIO()), redirect_stderr(StringIO()) as error,
              patch.object(control.Path, 'read_bytes', lambda p: json.dumps(docs[str(p)]).encode())):
            control.main()
            r['preparation'][1]['previewWork']['previous']['cavities']['differences'] = 1
            with self.assertRaises(SystemExit) as status:
                control.main()
            self.assertEqual(status.exception.code, 2)
            self.assertIn('differs from direct sample', error.getvalue())

    @staticmethod
    def expired_prediction():
        writer, reader, marker = on_miss_pair(lambda: trace_pair(timeout=True))
        evidence = control.rows(reader, 'prediction')
        reader['observations'].remove(evidence[-1])
        submission = evidence[-2]
        for row in reader['observations']:
            if row['actor'] == control.FIRST and row['tick'] >= 118:
                row['travel']['search'] = submission['travel']['search'].copy()
        for sample in reader['preparation']:
            if sample['serverTick'] >= submission['serverTick']:
                sample.update(chunks=0, predictions=3, requests=[], ticketRadius=0,
                              previewStage='running', readiness='previewing')
                sample.pop('arrival', None)
        snapshots = reader['arrivalTrace']['generation']['snapshots']
        snapshots[:] = [s for s in snapshots if s['serverTick'] != 28]
        return writer, reader, marker

    def test_timeout_during_final_prediction_has_no_first_ticket_or_recontact(self):
        w, r, m = self.expired_prediction()
        detail = json.loads(control.failure_detail(r).split('Reported failure ')[1])
        self.assertTrue(detail['heldTimeout'])
        self.assertEqual(dict(x=-1051, z=-1297), detail['pendingPrediction']['column'])
        self.assertEqual(3, detail['pendingPrediction']['completed'])
        self.assertEqual(26, detail['pendingPrediction']['observed']['firstTick'])
        self.assertNotIn('firstTicketToFailure', detail)
        with self.assertRaisesRegex(ValueError, 'changed first ticket'):
            control.worker_trace(r, timeout=True)
        with self.assertRaises(ValueError):
            control.validate(w, r, m, require_trace=True)

    def test_changed_preview_or_unauthorized_request_cannot_clear_timeout_controls(self):
        for change in (lambda r: control.rows(r, 'return-failed')[0]['travel']['search'].update(pending=None),
                       lambda r: r['preparation'][-1].update(ticketRadius=1),
                       lambda r: r['preparation'][-1].update(requests=[{}]),
                       lambda r: r['preparation'][-1].update(previewStage='idle'),
                       lambda r: r['preparation'][-1].update(examined=1)):
            _, reader, _ = self.expired_prediction()
            change(reader)
            detail = json.loads(control.failure_detail(reader).split('Reported failure ')[1])
            with self.subTest(change=change):
                self.assertIn('traceError', detail)
                self.assertNotIn('pendingPrediction', detail)

    def test_returned_answer_must_be_consumed_on_the_next_authorized_tick(self):
        writer, reader, marker = on_miss_pair()
        reader['preparation'][0]['previewStage'] = 'returned'
        control.validate(writer, reader, marker)
        reader['preparation'][1]['previewStage'] = 'returned'
        with self.assertRaisesRegex(ValueError, 'left idle'):
            control.validate(writer, reader, marker)

    def test_accept_slow_provider_and_inflight_writer_cancellation(self):
        writer, reader, marker = on_miss_pair()
        control.validate(writer, reader, marker, require_trace=True)
        self.assertEqual(5, len(control.rows(reader, 'prediction')))
        self.assertEqual(2, len(control.rows(writer, 'prediction')))
        with self.assertRaisesRegex(ValueError, 'different preview dispatch'):
            control.on_miss(*trace_pair(), required=True)

    def test_refuse_a_gap_or_a_silent_protocol_change(self):
        writer, reader, marker = trace_pair()
        for report in (writer, reader, marker):
            report['previewDispatch'] = 'on-miss'
        with self.assertRaisesRegex(ValueError, 'idle tick'):
            control.validate(writer, reader, marker)
        for index in range(3):
            reports = on_miss_pair()
            reports[index].pop('previewDispatch')
            with self.assertRaisesRegex(ValueError, 'different preview dispatch'):
                control.validate(*reports)

    def test_reject_duplicate_wrong_or_post_decision_dispatch(self):
        for mutate in (lambda s: s[1].update(pending=s[0]['pending']),
                       lambda s: s[1].update(previews=1),
                       lambda s: s[2].update(predictions=s[1]['predictions']),
                       lambda s: s[3].update(pending=None),
                       lambda s: s[-1].update(pending=s[0]['pending'])):
            reports = on_miss_pair()
            mutate([r['travel']['search'] for r in control.rows(reports[1], 'prediction')])
            with self.assertRaises(ValueError):
                control.validate(*reports)

    def test_wall_tanks_require_matched_spatial_evidence_for_first_and_retry(self):
        from unittest.mock import patch
        for factory, verify in ((trace_pair, control.validate), (recontact_pair, control.verify_recontact)):
            writer, reader, marker = on_miss_pair(factory)
            for doc in (writer, reader, marker):
                doc['profile'] = '8'*64
            for doc in (writer, reader):
                doc['constructionVersion'] = 8
                doc['checks'].remove('paired-construction-seven')
                doc['checks'].append('wall-tank-construction-eight')
            proof = dict(seed=42, constructionVersion=8, construction7Profile=control.PROFILE,
                         profile=writer['profile'], returnSurvey={'73': {'exit': control.EXIT}})
            reports = writer, reader, marker
            with self.assertRaises(ValueError):
                verify(*reports)
            with patch('prison_doors.compare') as compare:
                verify(*reports, wall_tanks=[proof, proof])
                compare.assert_called_once_with(proof, proof, require_hints=True)
                for edit in (dict(seed=43), dict(constructionVersion=7), dict(profile=control.PROFILE),
                             dict(construction7Profile='8'*64), dict(returnSurvey={'73': {'exit': '0, 73, 0'}})):
                    with self.assertRaises(ValueError):
                        verify(*reports, wall_tanks=[proof, dict(proof, **edit)])
                reader['checks'].remove('wall-tank-construction-eight')
                with self.assertRaises(ValueError):
                    verify(*reports, wall_tanks=[proof, proof])

    def test_keep_first_deadline_failure_separate_from_recovery(self):
        reports = on_miss_pair(recontact_pair)
        self.assertEqual('-1051, 408, -1297', control.verify_recontact(*reports))
        with self.assertRaises(ValueError):
            control.validate(*reports)

    def test_refuse_a_reset_watch_or_lost_second_interval(self):
        for change in ('lost', 'reset', 'moved', 'gap'):
            w, r, m = on_miss_pair(recontact_pair)
            retry = r['recontact']
            if change == 'lost':
                retry.pop('arrivalTrace')
            elif change == 'moved':
                retry['arrivalTrace']['chunkX'] += 1
            elif change == 'gap':
                retry['arrivalTrace']['generation']['snapshots'].pop(0)
            else:
                last = r['arrivalTrace']['generation']['snapshots'][-1]
                stage = 'minecraft:structure_starts'
                last.update(tasks={stage: dict(entered=1, returned=0, completed=0, threw=0, failed=0)},
                            running=dict(id=1, stage=stage, ageMs=3000, x=-64, z=-85))
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.verify_recontact(w, r, m)

    def test_two_timeouts_retain_the_active_structure_and_never_qualify_a_return(self):
        w, reader, m = on_miss_pair(recontact_pair)
        reader.update(phase='RETRY_RETURN', tick=246, error='Fresh contact also failed')
        reader['trace'].pop()
        retry = reader['recontact']
        retry['outcome'] = 'timeout'
        attempt = dict(number=1, task=1, structure='test:keep', x=-64, z=-85)
        stage = 'minecraft:structure_starts'
        last = reader['arrivalTrace']['generation']['snapshots'][-1]
        trace = retry['arrivalTrace']
        trace['closedAt'] = 245
        snapshots = trace['generation']['snapshots']
        snapshots.pop()
        snapshots.extend(dict(last, serverTick=tick) for tick in range(165, 246, 10))
        for sample in [last, *snapshots]:
            age = 50*sample['serverTick']
            sample.update(tasks={stage: dict(entered=1, returned=0, completed=0, threw=0, failed=0)},
                          placements=dict(entered=1, finished=0),
                          running=dict(id=1, stage=stage, x=-64, z=-85, ageMs=age,
                                       placement=dict(attempt, ageMs=age-40)))
        pending = retry['preparation']
        pending.extend(dict(pending[-1], serverTick=t, ticksLeft=245-t, elapsedMs=t*50) for t in range(164,246))
        retry['observations'] = [row for row in retry['observations'] if row['tick'] < 164]
        ticket = control.rows(retry, 'prediction')[-1]
        retry['observations'].append(dict(ticket, why='return-failed', tick=246, serverTick=246, returnTimeouts=2,
            travel=dict(ticket['travel'], outcome='timeout', pending=False, activeTrips=0, requests=[], ticketRadius=0)))
        summary = control.double_timeout(reader)
        self.assertEqual(0, summary['retryExamined'])
        self.assertEqual('test:keep', summary['second'][0]['placement']['structure'])
        with self.assertRaises(ValueError):
            control.verify_recontact(w, reader, m)
        snapshots[0]['running']['placement']['structure'] = 'test:other'
        with self.assertRaisesRegex(ValueError, 'changed placement'):
            control.double_timeout(reader)


class PrivateTimeoutAdvice(unittest.TestCase):
    @staticmethod
    def marked(*, preview=False, second_timeout=False):
        if preview:
            w, r, m = PreviewRecontact.pair(expire_again=second_timeout)
            held, released = 'held_preview_timeout', 'eligible'
        else:
            w, r, m = on_miss_pair(recontact_pair)
            held, released = 'held_retry', 'retry'
        for report in (w, r, m):
            report['timeoutAdvice'] = 'private-v1'
        r['statusReplies'] = ['eligible', held]
        control.rows(r, 'ask-status')[1]['expectedReply'] = held
        trial = r['recontact']
        trial.update(releaseReplies=['eligible', held, released], releasePeerReplies=[])
        if second_timeout:
            trial.pop('statusReplies')
            trial.pop('peerReplies')
        else:
            trial['statusReplies'] = trial['releaseReplies'].copy()
        query, = control.rows(trial, 'ask-status')
        query.update(expectedReply=released, operator=False, visited=True, discovered=True)
        old = control.rows(r, 'return-failed')[0]['travel']
        query['travel'] = dict(old, contact='')
        control.actors(trial, 'RETRY_RETURN')[0]['travel'] = dict(old, contact='')
        return w, r, m

    def test_private_timeout_advice_is_bound_to_first_search_and_both_processes(self):
        for preview in (True, False):
            w, r, m = self.marked(preview=preview)
            self.assertEqual('-1051, 408, -1297', control.verify_recontact(w, r, m, preview=preview))
            with self.assertRaisesRegex(ValueError, 'retry cannot qualify'):
                control.validate(w, r, m)
            for doc in (w, r, m):
                value = doc.pop('timeoutAdvice')
                with self.assertRaisesRegex(ValueError, 'different timeout advice'):
                    control.verify_recontact(w, r, m, preview=preview)
                doc['timeoutAdvice'] = value

    def test_changed_search_leaked_or_unsent_replies_are_rejected(self):
        for change in (lambda t: t['releasePeerReplies'].append('retry'),
                       lambda t: t.pop('releaseReplies'),
                       lambda t: t['releaseReplies'].pop(),
                       lambda t: t['releaseReplies'].__setitem__(2, 'eligible'),
                       lambda t: t['statusReplies'].__setitem__(1, 'held_timeout'),
                       lambda t: control.rows(t, 'ask-status')[0].update(expectedReply='eligible'),
                       lambda t: control.rows(t, 'ask-status')[0]['travel'].update(search=None),
                       lambda t: control.rows(t, 'ask-status')[0].update(operator=True)):
            w, r, m = self.marked()
            change(r['recontact'])
            with self.subTest(line=change.__code__.co_firstlineno), self.assertRaises(ValueError):
                control.verify_recontact(w, r, m)
        w, r, m = self.marked()
        # Agreeing packet and expectation still cannot claim a pending
        # prediction when a dry area had already been requested.
        r['statusReplies'][1] = 'held_preview_timeout'
        control.rows(r, 'ask-status')[1]['expectedReply'] = 'held_preview_timeout'
        with self.assertRaisesRegex(ValueError, 'timeout reply'):
            control.verify_recontact(w, r, m)

    def test_advice_cli_preserves_failure_and_rejects_legacy_reports(self):
        from contextlib import redirect_stderr, redirect_stdout
        from io import StringIO
        from unittest.mock import patch
        for (w, r, m), flag, expected, message in (
                (self.marked(), '--check-recontact', 1, 'Separate fresh contact landed'),
                (self.marked(preview=True), '--check-preview-recontact', 1, 'Separate fresh contact landed'),
                (self.marked(preview=True, second_timeout=True), '--check-preview-recontact', 2, 'privateReplies'),
                (recontact_pair(), '--check-recontact', 2, 'different timeout advice observers')):
            args = ['prison_spawn_status.py', 'writer', 'marker', '--reader', 'reader',
                    '--require-timeout-advice', flag]
            docs = {'writer': w, 'reader': r, 'marker': m}
            output = StringIO()
            with (patch('sys.argv', args), redirect_stderr(output), redirect_stdout(output),
                  patch.object(control.Path, 'read_bytes', lambda p: json.dumps(docs[str(p)]).encode())):
                with self.assertRaises(SystemExit) as status:
                    control.main()
            self.assertEqual(status.exception.code, expected, output.getvalue()[-400:])
            self.assertIn(message, output.getvalue())

    def test_failed_contacts_still_require_the_writer_save_and_a_new_process(self):
        w, r, _ = self.marked(preview=True, second_timeout=True)
        control.matching_reader(w, r)
        for fields in (dict(pid=w['pid']), dict(pid=True), dict(mode='write'), dict(world='unrelated'),
                       dict(session='other'), dict(first=w['second']), dict(pinned=False),
                       dict(regions=1), dict(skyweave_prison='legacy'), dict(overflightPosition='0, 0, 0')):
            with self.subTest(fields=fields), self.assertRaises(ValueError):
                control.matching_reader(w, dict(r, **fields))

    def test_two_timeouts_keep_actual_release_replies(self):
        _, r, _ = self.marked(preview=True, second_timeout=True)
        self.assertEqual(['eligible', 'held_preview_timeout', 'eligible'],
                         control.double_timeout(r, preview=True)['privateReplies'])
        r['recontact']['releaseReplies'][2] = 'retry'
        with self.assertRaisesRegex(ValueError, 'wrong private release'):
            control.double_timeout(r, preview=True)

    def test_no_retry_promised_for_a_center_or_an_examined_area(self):
        _, r, _ = self.marked()
        old = control.rows(r, 'return-failed')[0]['travel']['search']
        old['centers'] = [dict(x=control.MAIN['x'], z=control.MAIN['z'])]
        old['priority'] = [dict(column=old['centers'][0], dry=True)]
        self.assertEqual(('held_loading_timeout', 'eligible'), control.timeout_replies(r))
        old['examined'] = 1
        self.assertEqual(('held_timeout', 'eligible'), control.timeout_replies(r))


class PreviewRecontact(unittest.TestCase):
    @staticmethod
    def pair(*, expire_again=False):
        w, r, m = on_miss_pair(recontact_pair)
        _, expired, _ = PreviewDispatch.expired_prediction()
        for name in ('observations', 'preparation', 'arrivalTrace'):
            r[name] = expired[name]
        r['checks'].remove('uninspected-dry-area-at-timeout')
        r['checks'].extend(['explicit-preview-recontact', 'unresolved-preview-at-timeout'])
        retry = r['recontact']
        retry['observations'] = [row for row in retry['observations'] if row['tick'] <= 144]
        # Replay a complete opening sweep after the separate release. Only
        # the contact boundary changes. Never copy the first pending result.
        _, fresh, _ = PreviewDispatch.expired_prediction() if expire_again else on_miss_pair()
        retry['arrivalTrace'] = fresh['arrivalTrace']
        retry['arrivalTrace']['closedAt'] += 128
        for row in retry['arrivalTrace']['generation']['snapshots']:
            row['serverTick'] += 128
        retry['preparation'] = fresh['preparation']
        for row in retry['preparation']:
            row['serverTick'] += 128
            row['elapsedMs'] += 6400
        for row in fresh['observations']:
            if row['tick'] <= 16 or row['tick'] > 118:
                continue
            row.update(tick=row['tick']+128, serverTick=row['serverTick']+128,
                       phase=row['phase'].replace('SPAWN_', 'RETRY_'),
                       returnTimeouts=int(row['actor'] == control.FIRST)+int(row['why']=='return-failed'),
                       preparing=2)
            if row['why']=='status-complete' and row['actor']==control.FIRST:
                row['travel'].update(outcome='arrived', requests=[], ticketRadius=0, pending=False,
                                     activeTrips=0, search=control.rows(fresh, 'landing')[0]['travel']['search'])
            retry['observations'].append(row)
        if expire_again:
            r.update(tick=246, phase='RETRY_RETURN', error='Fresh contact also failed')
            retry['outcome'] = 'timeout'
            r['trace'].pop()
        else:
            r.update(tick=194)
            r['trace'][-1] = '174 RETRY_LANDED'
        for report in (w, r, m):
            report['previewSteps'] = 'operations-v1'
        for interval in (w, r, retry):
            for row in interval['preparation']:
                if row['previewStage'] == 'running':
                    row['providerStep'] = 'COLUMN' if row['predictions']==3 else 'OWNER'
        return w, r, m

    def test_unresolved_preview_only_allows_a_new_center_first_contact(self):
        w, r, m = self.pair()
        self.assertEqual('-1051, 408, -1297', control.verify_recontact(w, r, m, preview=True))
        with self.assertRaises(ValueError):
            control.verify_recontact(w, r, m)
        with self.assertRaises(ValueError):
            control.validate(w, r, m, require_trace=True)
        with self.assertRaises(ValueError):
            control.verify_recontact(*on_miss_pair(recontact_pair), preview=True)

    def test_cannot_promote_an_unfinished_prediction_or_reuse_its_time(self):
        for change in (lambda r: control.rows(r['recontact'], 'prediction')[0]['travel']['search'].update(
                           pending=dict(x=-1051, z=-1297)),
                       lambda r: r['recontact']['preparation'][0].update(ticksLeft=99),
                       lambda r: r['checks'].remove('explicit-preview-recontact'),
                       lambda r: r['checks'].append('uninspected-dry-area-at-timeout'),
                       lambda r: r['preparation'][-1].update(ticketRadius=1),
                       lambda r: control.rows(r, 'prediction')[-1]['travel'].update(ticketRadius=1),
                       lambda r: r['recontact']['preparation'][0].update(examined=1)):
            w, r, m = self.pair()
            change(r)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.verify_recontact(w, r, m, preview=True)

    def test_monotonic_only_within_one_submission_and_matching_observers(self):
        w, r, m = self.pair()
        r['preparation'][-1]['providerStep'] = 'RIVER'
        control.verify_recontact(w, r, m, preview=True)
        for change in (lambda r: r.pop('previewSteps'),
                       lambda r: r['preparation'][-1].pop('providerStep'),
                       lambda r: r['preparation'][-1].update(providerStep='UNKNOWN'),
                       lambda r: r['preparation'][-1].update(providerStep='OWNER'),
                       lambda r: r['recontact']['preparation'][-1].update(providerStep='DISPATCH')):
            w, r, m = self.pair()
            change(r)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.verify_recontact(w, r, m, preview=True)
        w, r, m = self.pair()
        m.pop('previewSteps')
        with self.assertRaises(ValueError):
            control.verify_recontact(w, r, m, preview=True)

    def test_two_unresolved_predictions_are_two_failures(self):
        w, r, m = self.pair(expire_again=True)
        detail = control.double_timeout(r, preview=True)
        self.assertIsNone(detail['finalArrival'])
        for key, tick in (('firstPreview', 26), ('retryPreview', 154)):
            self.assertEqual({'COLUMN': 92}, detail[key]['sampleTicks'])
            self.assertEqual(tick, detail[key]['observed']['firstTick'])
        with self.assertRaises(ValueError):
            control.verify_recontact(w, r, m, preview=True)

    def test_failure_diagnostic_requires_release_and_both_original_deadlines(self):
        for change in (lambda r: r['trace'].append('247 RETRY_LANDED'),
                       lambda r: r['statusReplies'].pop(),
                       lambda r: control.rows(r['recontact'], 'ask-status')[0]['travel'].update(activeTrips=1),
                       lambda r: r['recontact']['preparation'][-1].update(ticksLeft=1),
                       lambda r: r['preparation'].pop()):
            _, r, _ = self.pair(expire_again=True)
            change(r)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.double_timeout(r, preview=True)

    def test_cli_runner_exit_does_not_repair_an_expired_contact(self):
        from contextlib import redirect_stderr
        from io import StringIO
        from unittest.mock import patch
        w, r, m = self.pair(expire_again=True)
        empty = dict(requests=0, matches=0, computed=0, reused=0, compared=0, differences=0,
                     promotions=0, avoided=0)
        for interval in (w, r, r['recontact']):
            for sample in interval['arrivalTrace']['generation']['snapshots']:
                sample.update(plans=dict(entered=0, finished=0),
                              fits=dict(entered=0, finished=0, measured=0, cavities=empty))
        preview = dict(submission=4, x=-1051, z=-1297,
                       run=dict(startOffsetNanos=-50, endOffsetNanos=20, stateAtExit='CANCELLED'))
        r['taskRelease'] = [dict(serverTick=t, openedNanos=t-100, sampleNanos=t,
                                 elapsedNanos=300-t, lastPreview=preview, calls=[])
                            for t in (117, 245)]
        docs = {'writer': w, 'reader': r, 'marker': m}
        args = ['prison_spawn_status.py', 'writer', 'marker', '--reader', 'reader',
                '--require-provider-steps', '--require-task-release', '--check-preview-recontact']
        for expected in ('"atStop": "exited"', 'missing or extra deadline release'):
            output = StringIO()
            with (patch('sys.argv', args), redirect_stderr(output),
                  patch.object(control.Path, 'read_bytes', lambda p: json.dumps(docs[str(p)]).encode())):
                with self.assertRaises(SystemExit) as status:
                    control.main()
            self.assertEqual(2, status.exception.code)
            self.assertIn('Two failed contacts', output.getvalue())
            self.assertIn(expected, output.getvalue())
            self.assertIn('"retryPreview"', output.getvalue())
            r['taskRelease'].pop()

    def test_cli_keeps_recovery_and_cold_success_separate(self):
        from contextlib import redirect_stderr, redirect_stdout
        from io import StringIO
        from unittest.mock import patch
        for expired, flag, expected, message in (
                (False, '--check-preview-recontact', 1, 'Separate fresh contact landed'),
                (False, '--check-recontact', 2, 'changed first ticket'),
                (False, '--require-arrival-trace', 2, 'retry cannot qualify first contact'),
                (True, '--check-preview-recontact', 2, 'Two failed contacts')):
            w, r, m = self.pair(expire_again=expired)
            docs = {'writer': w, 'reader': r, 'marker': m}
            args = ['prison_spawn_status.py', 'writer', 'marker', '--reader', 'reader',
                    '--require-provider-steps', flag]
            output = StringIO()
            with (self.subTest(expired=expired, flag=flag), patch('sys.argv', args),
                  patch.object(control.Path, 'read_bytes', lambda p: json.dumps(docs[str(p)]).encode()),
                  redirect_stderr(output), redirect_stdout(output)):
                with self.assertRaises(SystemExit) as exit_status:
                    control.main()
                self.assertEqual(expected, exit_status.exception.code)
                self.assertIn(message, output.getvalue())
                if flag == '--check-preview-recontact':
                    self.assertIn('"sampleTicks": {"COLUMN": 92}', output.getvalue())


class Recontact(unittest.TestCase):
    def test_verified_recovery_does_not_pass_first_contact(self):
        args = recontact_pair()
        self.assertEqual('-1051, 408, -1297', control.verify_recontact(*args))
        with self.assertRaises(ValueError):
            control.validate(*args)
        with self.assertRaises(ValueError):
            control.timeout_controls(args[1])

    def test_reject_changed_deadline_or_inherited_approval(self):
        for mutate in (lambda t: t['preparation'][0].update(ticksLeft=101),
                       lambda t: control.actors(t, 'RETRY_RETURN')[0]['travel'].update(contact=control.EXIT),
                       lambda t: control.rows(t, 'ask-status')[0].update(block=control.EXIT),
                       lambda t: control.rows(t, 'prediction')[0]['travel']['search'].update(pending=control.MAIN),
                       lambda t: control.rows(t, 'landing')[0]['travel'].update(ticketRadius=1),
                       lambda t: control.rows(t, 'teleport-event')[0]['destinationState'].update(entitiesLoaded=False),
                       lambda t: control.rows(t, 'status-complete')[0].update(transfers=2),
                       lambda t: t['peerReplies'].append('eligible')):
            w, r, m = recontact_pair()
            mutate(r['recontact'])
            with self.assertRaises(ValueError):
                control.verify_recontact(w, r, m)

    def test_reject_lost_first_failure_or_substitute_session(self):
        for mutate in (lambda r: r.update(passed=True), lambda r: r.update(session='other'),
                       lambda r: r.update(coldFailure='cancelled'),
                       lambda r: r['preparation'].pop(), lambda r: r.update(statusReplies=['eligible'])):
            w, r, m = recontact_pair()
            mutate(r)
            with self.assertRaises(ValueError):
                control.verify_recontact(w, r, m)


class ArrivalDependencies(unittest.TestCase):
    def planning_report(self):
        _, reader, _ = on_miss_pair(lambda: trace_pair(timeout=True))
        snapshots = reader['arrivalTrace']['generation']['snapshots']
        for row in snapshots:
            row.update(plans=dict(entered=0, finished=0), fits=dict(entered=0, finished=0))
        stage = 'minecraft:structure_starts'
        request = dict(number=1, task=1, cellX=-1, cellZ=-2, family='outposts')
        fit = dict(request, number=2, family='villages', request=1)
        other = dict(request, number=2, task=2, family='villages')
        for row, age in zip(snapshots[-2:], (2000, 2400)):
            row.update(tasks={stage: dict(entered=2, returned=0, completed=0, threw=0, failed=0)},
                       running=dict(id=1, stage=stage, x=-64, z=-85, ageMs=age,
                                    plan=dict(request, ageMs=age-10), fit=dict(fit, ageMs=age-30)),
                       secondRunning=dict(id=2, stage=stage, x=-62, z=-94, ageMs=age-100,
                                          plan=dict(other, ageMs=age-102),
                                          frames=['java.lang.Object.wait0', 'java.lang.Object.wait',
                                                  'design.inherent.skyweavecompat.terrain.structure.OrderedPlan.claim'],
                                          omitted=0, callers=[]),
                       plans=dict(entered=2, finished=0),
                       fits=dict(entered=2, finished=1, longest=dict(fit, number=1, family='portals', nanos=5000)))
        return reader

    def test_ongoing_family_work_is_distinct_from_a_waiter_and_completed_step(self):
        reader = self.planning_report()
        control.require_plans(reader)
        detail = control.dependency_trace(reader, timeout=True)
        first, other = detail['outstanding']
        self.assertEqual(first['plan']['family'], 'outposts')
        self.assertEqual(first['fit']['family'], 'villages')
        self.assertFalse(first['sampledWait'])
        self.assertEqual(other['plan']['family'], 'villages')
        self.assertTrue(other['sampledWait'])
        self.assertNotIn('fit', other)
        self.assertEqual('portals', detail['fits']['longest']['family'])
        self.assertEqual(0, detail['plans']['finished'])
        # An absent stack cannot demonstrate a wait by itself.
        row = reader['arrivalTrace']['generation']['snapshots'][-1]
        row['secondRunning']['frames'] = []
        self.assertFalse(control.dependency_trace(reader, timeout=True)['outstanding'][1]['sampledWait'])

    def cavity_report(self):
        reader = self.planning_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            fits.update(measured=0, cavities=dict(requests=0, matches=0, computed=0, reused=0, compared=0, differences=0))
            if fits['finished']:
                counts = dict(requests=31, matches=12, computed=112, reused=10, compared=1, differences=0)
                fits.update(measured=1, cavities=counts)
                fits['longest']['cavities'] = counts.copy()
                row['running']['fit']['cavities'] = dict(requests=64, matches=8, computed=97, reused=50,
                                                        compared=1, differences=0)
        return reader

    def collision_report(self):
        reader = self.cavity_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            if fits['finished']:
                fits['cavities'].update(promotions=3, avoided=7)
                fits['longest']['cavities'].update(promotions=3, avoided=7)
                row['running']['fit']['cavities'].update(promotions=1, avoided=35)
            else:
                fits['cavities'].update(promotions=0, avoided=0)
        return reader

    def extended_report(self):
        reader = self.collision_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            if fits['finished']:
                fits['cavities'].update(deepPromotions=2, extraAvoided=5)
                fits['longest']['cavities'].update(deepPromotions=2, extraAvoided=5)
                row['running']['fit']['cavities'].update(deepPromotions=1, extraAvoided=11)
            else:
                fits['cavities'].update(deepPromotions=0, extraAvoided=0)
        return reader

    def adaptive_report(self):
        reader = self.extended_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            if fits['finished']:
                fits['cavities'].update(tailPromotions=1, tailAvoided=4)
                fits['longest']['cavities'].update(tailPromotions=1, tailAvoided=4)
                row['running']['fit']['cavities'].update(tailPromotions=1, tailAvoided=9)
            else:
                fits['cavities'].update(tailPromotions=0, tailAvoided=0)
        return reader

    def drainage_report(self):
        reader = self.adaptive_report()
        empty = dict(entered=0, returned=0, cells=0, nanos=0, longestNanos=0, overlap=False)
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            fits['traceSinks'] = True
            if fits['finished']:
                fits['longest']['sinks'] = dict(empty, entered=1, returned=1, cells=256, nanos=10, longestNanos=10)
                row['running']['fit']['sinks'] = dict(empty, entered=1, cells=65536)
        return reader

    def reuse_report(self):
        reader = self.drainage_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            fits['traceDrainage'] = True
            if fits['finished']:
                fits['longest']['sinks']['drainage'] = dict(reads=256, hits=128, heightHits=50, compared=1, differences=0)
                row['running']['fit']['sinks']['drainage'] = dict(reads=0, hits=0, heightHits=0, compared=0, differences=0)
        return reader

    def window_report(self):
        reader = self.reuse_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            fits['drainageWindow'] = 512
            if fits['finished']:
                fits['longest']['sinks']['drainage'].update(gained=125, lost=3)
                row['running']['fit']['sinks']['drainage'].update(gained=0, lost=0)
        return reader

    def climate_report(self):
        reader = self.window_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            fits['sinkClimate'] = 'native-inputs-v1'
            fits.update(sinkFits=fits['finished'], drainageDifferences=0,
                        climateTotal=dict(mouths=0, reads=0, skipped=0, hits=0, compared=0, differences=0))
            if fits['finished']:
                fits['longest']['sinks']['climate'] = dict(
                    mouths=256, reads=254, skipped=5, hits=125, compared=1, differences=0)
                fits['climateTotal'] = fits['longest']['sinks']['climate'].copy()
                row['running']['fit']['sinks']['climate'] = dict(
                    mouths=0, reads=0, skipped=0, hits=0, compared=0, differences=0)
        return reader

    def test_mouth_observations_required_across_contacts_and_before_first_grid(self):
        reader = self.climate_report()
        control.require_plans(reader, climate=True)
        control.dependency_trace(reader, timeout=True)
        reader['recontact'] = self.window_report()
        with self.assertRaisesRegex(ValueError, 'missing native sink climate'):
            control.require_plans(reader, climate=True)
        for change in (lambda r: r['fits'].pop('sinkClimate'),
                       lambda r: r['fits'].update(sinkClimate='old'),
                       lambda r: r['fits'].update(sinkFits=0),
                       lambda r: r['fits'].update(drainageDifferences=1),
                       lambda r: r['fits']['climateTotal'].update(differences=1),
                       lambda r: r['fits']['climateTotal'].update(mouths=257),
                       lambda r: r['running']['fit']['sinks'].pop('climate'),
                       lambda r: r['fits']['longest']['sinks'].pop('climate')):
            reader = self.climate_report()
            change(reader['arrivalTrace']['generation']['snapshots'][-1])
            with self.subTest(line=change.__code__.co_firstlineno), self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_mouth_observations_reject_aliases_and_impossible_totals(self):
        for fields in (dict(reads=257), dict(skipped=129), dict(hits=250),
                       dict(compared=0), dict(differences=1), dict(compared=True), dict(hits=-1)):
            reader = self.climate_report()
            row = reader['arrivalTrace']['generation']['snapshots'][-1]
            row['fits']['longest']['sinks']['climate'].update(fields)
            with self.subTest(fields=fields), self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_comparison_stride_restarts_per_fit_in_aggregate(self):
        from prison_generation import climate_counts
        values = dict(mouths=12, reads=10, hits=5, skipped=0, compared=3, differences=0)
        climate_counts(values, fits=3)
        for n in (0, 1, 2):
            with self.assertRaises(ValueError):
                climate_counts(values, fits=n)

    def test_climate_progress_and_release_do_not_double_count_one_fit(self):
        from prison_generation import sink_counts
        reader = self.climate_report()
        sinks = reader['arrivalTrace']['generation']['snapshots'][-1]['fits']['longest']['sinks']
        release = dict(calls=[dict(id=18, fit=1, events=[dict(kind='fit', normal=True, sinks=sinks)])])
        rows = control.released_drainage([release, release])
        self.assertEqual(1, len(rows))
        self.assertEqual(124, rows[0]['climate']['avoided'])
        for fields in (dict(hits=124), dict(skipped=4), dict(mouths=255), dict(reads=255), dict(hits=126)):
            after = dict(sinks, climate=dict(sinks['climate'], **fields))
            with self.subTest(fields=fields), self.assertRaises(ValueError):
                sink_counts(after, sinks, finished=True, fit=True)
        legacy = dict(sinks)
        del legacy['climate']
        with self.assertRaisesRegex(ValueError, 'changed sink climate'):
            sink_counts(legacy, sinks, finished=True, fit=True)

    def test_window_is_required_even_before_any_sink_work(self):
        reader = self.window_report()
        control.require_plans(reader, fit_sinks=True, window=True)
        control.dependency_trace(reader, timeout=True)
        reader['recontact'] = self.reuse_report()
        with self.assertRaisesRegex(ValueError, 'missing drainage window'):
            control.require_plans(reader, fit_sinks=True, window=True)
        for change in (lambda r: r['fits'].pop('drainageWindow'),
                       lambda r: r['fits'].update(drainageWindow=256),
                       lambda r: r['fits'].update(drainageWindow=512.0),
                       lambda r: r['fits']['longest']['sinks']['drainage'].update(gained=129),
                       lambda r: r['fits']['longest']['sinks']['drainage'].update(lost=129),
                       lambda r: r['fits']['longest']['sinks']['drainage'].update(gained=False),
                       lambda r: r['running']['fit']['sinks']['drainage'].pop('lost'),
                       lambda r: r['running']['fit']['sinks']['drainage'].update(gained=1)):
            reader = self.window_report()
            change(reader['arrivalTrace']['generation']['snapshots'][-1])
            with self.subTest(line=change.__code__.co_firstlineno), self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_grid_requires_matching_arm_and_complete_verified_fits(self):
        reader = self.reuse_report()
        control.require_plans(reader, fit_sinks=True, drainage=True)
        control.dependency_trace(reader, timeout=True)
        reader['recontact'] = self.drainage_report()
        with self.assertRaisesRegex(ValueError, 'missing fit drainage observations'):
            control.require_plans(reader, fit_sinks=True, drainage=True)
        for change in (lambda r: r['fits'].pop('traceDrainage'),
                       lambda r: r['running']['fit']['sinks'].pop('drainage'),
                       lambda r: r['fits']['longest']['sinks']['drainage'].update(reads=255),
                       lambda r: r['fits']['longest']['sinks']['drainage'].update(compared=0),
                       lambda r: r['fits']['longest']['sinks']['drainage'].update(differences=1)):
            reader = self.reuse_report()
            change(reader['arrivalTrace']['generation']['snapshots'][-1])
            with self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_fit_drainage_is_independent_of_the_opening_prediction(self):
        reader = self.drainage_report()
        control.require_plans(reader, deep=True, tail=True, fit_sinks=True)
        row = reader['arrivalTrace']['generation']['snapshots'][-1]
        row['running']['fit']['sinks'].update(returned=1, nanos=100, longestNanos=100)
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(65536, detail['outstanding'][0]['fit']['sinks']['cells'])
        self.assertEqual(10, detail['fits']['longest']['sinks']['nanos'])
        reader['recontact'] = self.adaptive_report()
        with self.assertRaisesRegex(ValueError, 'missing family sink'):
            control.require_plans(reader, deep=True, tail=True, fit_sinks=True)

    def test_fit_drainage_rejects_incomplete_exits_and_inconsistent_clocks(self):
        for change in (lambda r: r['fits'].pop('traceSinks'),
                       lambda r: r['fits'].update(traceSinks=1),
                       lambda r: r['running']['fit'].pop('sinks'),
                       lambda r: r['running']['fit']['sinks'].update(cells=65535),
                       lambda r: r['running']['fit']['sinks'].update(overlap=True),
                       lambda r: r['fits']['longest']['sinks'].update(entered=2),
                       lambda r: r['fits']['longest']['sinks'].update(nanos=10**12, longestNanos=10**12)):
            reader = self.drainage_report()
            change(reader['arrivalTrace']['generation']['snapshots'][-1])
            with self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def prepared_report(self):
        reader = self.adaptive_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            for work in [fits, fits.get('longest'), row.get('running', {}).get('fit')]:
                if work:
                    sample = work['cavities']
                    count = sample['computed']
                    sample.update(hollow=count//2, bounded=count//3, freshCompared=(count+256)//257,
                                  freshDifferences=0)
        return reader

    def passage_report(self):
        reader = self.prepared_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            for work in [fits, fits.get('longest'), row.get('running', {}).get('fit')]:
                if work:
                    counts = work['cavities']
                    counts.update(dict.fromkeys(control.CAVITY_ORDER, 0))
                    if counts['computed']:
                        counts.update(preparedColumns=12, passages=32, chamberFirst=8, chamberStops=6, bFirst=12,
                                      noiseCalls=62, noiseSamples=1, orderedCalls=2, originalCalls=2)
        return reader

    def support_report(self):
        reader = self.passage_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            for work in [fits, fits.get('longest'), row.get('running', {}).get('fit')]:
                if work:
                    counts = work['cavities']
                    counts.update(dict.fromkeys(control.CAVITY_SUPPORT, 0))
                    if counts['computed']:
                        counts.update(supportColumns=6, supportRange=800, supportScanned=90, supportCompared=1,
                                      supportComputed=61, supportReused=8)
        return reader

    def octave_report(self):
        reader = self.support_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            fits = row['fits']
            for work in [fits, fits.get('longest'), row.get('running', {}).get('fit')]:
                if work:
                    counts = work['cavities']
                    counts.update(dict.fromkeys(control.CAVITY_OCTAVES, 0))
                    if counts['noiseCalls']:
                        counts.update(octaveTests=62, twoOctaves=13, threeOctaves=24, nearThreshold=1,
                                      octaveCompared=1)
        return reader

    def test_octaves_require_native_comparisons_and_consistent_costs(self):
        reader = self.octave_report()
        control.require_plans(reader, octaves=True)
        detail = control.dependency_trace(reader, timeout=True)
        usage = detail['fits']['longest']['cavities']
        event = dict(kind='fit', normal=True, cavities=usage)
        release = dict(calls=[dict(id=17, fit=1, events=[event])])
        row, = control.released_passages([release, release])
        self.assertEqual((row['skippedOctaves'], row['minimumNetSkipped']), (50, 42))
        reader['recontact'] = self.support_report()
        with self.assertRaisesRegex(ValueError, 'missing octave counts'):
            control.require_plans(reader, octaves=True)
        for edit in (dict(octaveTests=61), dict(twoOctaves=38), dict(threeOctaves=49),
                     dict(nearThreshold=26), dict(octaveCompared=0), dict(octaveCompared=2),
                     dict(octaveDifferences=1), dict(threeOctaves=True), dict(twoOctaves=-1)):
            for slot in ('totals', 'longest', 'running'):
                reader = self.octave_report()
                row = reader['arrivalTrace']['generation']['snapshots'][-1]
                work = {'totals': row['fits'], 'longest': row['fits']['longest'],
                        'running': row['running']['fit']}[slot]
                work['cavities'].update(edit)
                with self.subTest(slot=slot, edit=edit), self.assertRaises(ValueError):
                    control.dependency_trace(reader, timeout=True)

    def test_octave_controls_restart_per_fit_and_continue_mid_interval(self):
        from prison_generation import check_octaves

        def counts(tests, samples):
            return dict(noiseCalls=tests, octaveTests=tests, octaveCompared=samples,
                        octaveDifferences=0, twoOctaves=0, threeOctaves=tests, nearThreshold=0)

        check_octaves(counts(0, 0), 0)
        check_octaves(counts(257, 1), 1)
        check_octaves(counts(258, 2), 1)
        # Independent fits with one and 256 queries each take a control.
        check_octaves(counts(257, 2), 2)
        # Inside one active fit a partial stride can have zero controls.
        check_octaves(counts(256, 0))
        check_octaves(counts(256, 1))
        for tests, samples, fits in ((257, 2, 1), (258, 1, 1), (257, 0, None),
                                     (257, 2, None), (514, 4, 2), (1, 2, 2)):
            with self.subTest(tests=tests, samples=samples, fits=fits), self.assertRaises(ValueError):
                check_octaves(counts(tests, samples), fits)

    def test_octave_shortcuts_cannot_increase_during_a_pause(self):
        reader = self.octave_report()
        reader['arrivalTrace']['generation']['snapshots'][-1]['running']['fit']['cavities']['twoOctaves'] += 1
        with self.assertRaisesRegex(ValueError, 'impossible octave decisions'):
            control.dependency_trace(reader, timeout=True)

    def test_river_support_is_checked_on_both_contacts_and_at_every_fit(self):
        reader = self.support_report()
        control.require_plans(reader, support=True)
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(detail['fits']['longest']['cavities']['supportScanned'], 90)
        reader['recontact'] = self.passage_report()
        with self.assertRaisesRegex(ValueError, 'missing river support'):
            control.require_plans(reader, support=True)
        control.require_plans(reader, order=True)
        for edit in (dict(supportColumns=65), dict(supportColumns=True), dict(supportRange=5377),
                     dict(supportScanned=801), dict(supportScanned=68), dict(supportCompared=0),
                     dict(supportCompared=2), dict(supportDifferences=1), dict(supportReused=51),
                     dict(supportComputed=113), dict(supportComputed=-1)):
            for slot in ('totals', 'longest', 'running'):
                reader = self.support_report()
                row = reader['arrivalTrace']['generation']['snapshots'][-1]
                work = {'totals': row['fits'], 'longest': row['fits']['longest'],
                        'running': row['running']['fit']}[slot]
                work['cavities'].update(edit)
                with self.subTest(slot=slot, edit=edit), self.assertRaises(ValueError):
                    control.dependency_trace(reader, timeout=True)

    def test_river_support_cannot_gain_work_without_another_column_request(self):
        for edit in (dict(supportRange=801), dict(supportComputed=62), dict(supportScanned=91),
                     dict(supportColumns=7), dict(supportReused=9)):
            reader = self.support_report()
            reader['arrivalTrace']['generation']['snapshots'][-1]['running']['fit']['cavities'].update(edit)
            with self.subTest(edit=edit), self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_passage_order_is_required_on_both_contacts_and_checked_in_each_sample(self):
        reader = self.passage_report()
        control.require_plans(reader, order=True)
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(detail['fits']['cavities']['noiseCalls'], 62)
        reader['recontact'] = self.prepared_report()
        with self.assertRaisesRegex(ValueError, 'missing ordered passage costs'):
            control.require_plans(reader, order=True)
        for edit in (dict(preparedColumns=0), dict(preparedColumns=65), dict(noiseCalls=57), dict(noiseCalls=85), dict(noiseSamples=0),
                     dict(originalCalls=4), dict(orderedCalls=3), dict(chamberFirst=5),
                     dict(chamberStops=9), dict(bFirst=27), dict(passages=100), dict(bFirst=True)):
            for slot in ('totals', 'longest', 'running'):
                reader = self.passage_report()
                row = reader['arrivalTrace']['generation']['snapshots'][-1]
                work = {'totals': row['fits'], 'longest': row['fits']['longest'],
                        'running': row['running']['fit']}[slot]
                work['cavities'].update(edit)
                with self.subTest(edit=edit, slot=slot), self.assertRaises(ValueError):
                    control.dependency_trace(reader, timeout=True)

    def test_passage_costs_cannot_appear_after_an_unchanged_fit(self):
        for edit in (lambda u: u.update(preparedColumns=13), lambda u: u.update(noiseCalls=63), lambda u: u.pop('chamberStops'),
                     lambda u: u.update(passages=33, noiseCalls=64)):
            reader = self.passage_report()
            edit(reader['arrivalTrace']['generation']['snapshots'][-1]['running']['fit']['cavities'])
            with self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_fresh_cavity_checks_are_independent_and_required_on_both_contacts(self):
        reader = self.prepared_report()
        detail = control.dependency_trace(reader, timeout=True)
        self.assertGreater(detail['fits']['cavities']['bounded'], 0)
        control.require_plans(reader, deep=True, tail=True, prepared=True)
        reader['recontact'] = self.adaptive_report()
        with self.assertRaisesRegex(ValueError, 'missing prepared cavity'):
            control.require_plans(reader, deep=True, tail=True, prepared=True)
        control.require_plans(reader, deep=True, tail=True)

    def test_fresh_cavity_comparison_rejects_bad_bounds_and_drift(self):
        for change in (lambda u: u.update(freshDifferences=1),
                       lambda u: u.update(freshCompared=0),
                       lambda u: u.update(bounded=u['hollow']+1),
                       lambda u: u.update(hollow=u['computed']+1),
                       lambda u: u.update(freshCompared=True),
                       lambda u: u.pop('hollow')):
            for source in ('totals', 'longest', 'running'):
                reader = self.prepared_report()
                row = reader['arrivalTrace']['generation']['snapshots'][-1]
                fit = {'totals': row['fits'], 'longest': row['fits']['longest'],
                       'running': row['running']['fit']}[source]
                change(fit['cavities'])
                with self.subTest(source=source, change=change), self.assertRaises(ValueError):
                    control.dependency_trace(reader, timeout=True)

    def test_eight_column_comparison_requires_matching_contacts_and_nested_savings(self):
        reader = self.adaptive_report()
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(4, detail['fits']['cavities']['tailAvoided'])
        self.assertEqual(9, detail['outstanding'][0]['fit']['cavities']['tailAvoided'])
        control.require_plans(reader, deep=True, tail=True)
        reader['recontact'] = self.extended_report()
        with self.assertRaisesRegex(ValueError, 'missing eight-way comparisons'):
            control.require_plans(reader, deep=True, tail=True)
        control.require_plans(reader, deep=True)

    def test_eight_column_comparison_rejects_missing_or_inconsistent_work(self):
        for change in (lambda r: r['fits']['cavities'].pop('tailPromotions'),
                       lambda r: r['fits']['longest']['cavities'].update(tailAvoided=5),
                       lambda r: r['running']['fit']['cavities'].pop('extraAvoided'),
                       lambda r: r['running']['fit']['cavities'].update(tailPromotions=True),
                       lambda r: r['running']['fit']['cavities'].update(tailPromotions=2),
                       lambda r: r['running']['fit']['cavities'].update(tailPromotions=0),
                       lambda r: r['running']['fit']['cavities'].update(matches=56),
                       lambda r: r['running']['fit']['cavities'].update(tailAvoided=12),
                       lambda r: r['running']['fit']['cavities'].update(tailAvoided=10)):
            reader = self.adaptive_report()
            change(reader['arrivalTrace']['generation']['snapshots'][-1])
            with self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_fit_comparison_distinguishes_additional_savings_on_both_contacts(self):
        reader = self.extended_report()
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(5, detail['fits']['cavities']['extraAvoided'])
        self.assertEqual(11, detail['outstanding'][0]['fit']['cavities']['extraAvoided'])
        control.require_plans(reader, deep=True)
        reader['recontact'] = self.collision_report()
        with self.assertRaisesRegex(ValueError, 'missing four-way comparisons'):
            control.require_plans(reader, deep=True)
        control.require_plans(reader, collisions=True)

    def test_fit_comparison_rejects_impossible_totals_and_changed_samples(self):
        for change in (lambda r: r['fits']['cavities'].pop('extraAvoided'),
                       lambda r: r['fits']['longest']['cavities'].update(extraAvoided=6),
                       lambda r: r['running']['fit']['cavities'].update(deepPromotions=True),
                       lambda r: r['running']['fit']['cavities'].update(deepPromotions=0),
                       lambda r: r['running']['fit']['cavities'].update(deepPromotions=2),
                       lambda r: r['running']['fit']['cavities'].update(matches=60),
                       lambda r: r['running']['fit']['cavities'].update(extraAvoided=36),
                       lambda r: r['running']['fit']['cavities'].update(extraAvoided=12)):
            reader = self.extended_report()
            change(reader['arrivalTrace']['generation']['snapshots'][-1])
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_displaced_column_counters_are_required_on_both_contacts(self):
        reader = self.collision_report()
        control.require_plans(reader, collisions=True)
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(7, detail['fits']['cavities']['avoided'])
        self.assertEqual(35, detail['outstanding'][0]['fit']['cavities']['avoided'])
        reader['recontact'] = self.cavity_report()
        with self.assertRaisesRegex(ValueError, 'missing direct slot comparisons'):
            control.require_plans(reader, collisions=True)
        # Archived single-slot reports remain readable on their original terms.
        control.require_plans(reader, cavities=True)

    def test_displaced_column_reuse_cannot_hide_impossible_counts_or_change_schema(self):
        for change in (lambda r: r['fits']['cavities'].pop('avoided'),
                       lambda r: r['fits']['longest']['cavities'].pop('promotions'),
                       lambda r: r['running']['fit']['cavities'].update(promotions=True),
                       lambda r: r['running']['fit']['cavities'].update(promotions=9),
                       lambda r: r['running']['fit']['cavities'].update(promotions=0),
                       lambda r: r['running']['fit']['cavities'].update(avoided=51),
                       lambda r: r['running']['fit']['cavities'].update(avoided=34),
                       lambda r: r['running']['fit']['cavities'].update(promotions=8, avoided=49),
                       lambda r: r['running']['fit']['cavities'].update(matches=63),
                       lambda r: r['running']['fit']['cavities'].update(reused=900, avoided=897, compared=4),
                       lambda r: r['running']['fit']['cavities'].update(differences=1)):
            reader = self.collision_report()
            change(reader['arrivalTrace']['generation']['snapshots'][-1])
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_cavity_usage_separates_active_samples_from_completed_work(self):
        reader = self.cavity_report()
        control.require_plans(reader, cavities=True)
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(10, detail['fits']['cavities']['reused'])
        self.assertEqual(50, detail['outstanding'][0]['fit']['cavities']['reused'])
        last = reader['arrivalTrace']['generation']['snapshots'][-1]
        fit = last['running'].pop('fit')
        fit.pop('ageMs')
        fit['cavities'] = dict(requests=65, matches=9, computed=97, reused=56, compared=1, differences=0)
        last['fits'].update(finished=2, measured=2, longest=dict(fit, nanos=2100000000),
                            cavities=dict(requests=96, matches=21, computed=209, reused=66, compared=2, differences=0))
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(66, detail['fits']['cavities']['reused'])
        last['fits']['cavities']['reused'] -= 1
        with self.assertRaisesRegex(ValueError, 'missing completed cavity work'):
            control.dependency_trace(reader, timeout=True)

    def test_cavity_counts_cannot_charge_extra_work_to_the_only_finished_fit(self):
        reader = self.cavity_report()
        for row in reader['arrivalTrace']['generation']['snapshots']:
            if row['fits']['finished']:
                row['fits']['cavities']['requests'] += 1
        with self.assertRaisesRegex(ValueError, 'unattributed cavity work'):
            control.dependency_trace(reader, timeout=True)

    def test_two_fits_between_samples_each_compare_their_first_reuse(self):
        reader = self.cavity_report()
        for row in reader['arrivalTrace']['generation']['snapshots'][-2:]:
            row['running']['fit']['number'] = 3
            row['fits'].update(entered=3, measured=2, finished=2)
            row['fits']['cavities'].update(requests=33, matches=13, computed=113, reused=11, compared=2)
        control.dependency_trace(reader, timeout=True)
        # The aggregate alone could look valid with one comparison for 11 hits.
        # Removing the longest fit exposes the unverified reuse in the other one.
        for row in reader['arrivalTrace']['generation']['snapshots'][-2:]:
            row['fits']['cavities']['compared'] = 1
        with self.assertRaisesRegex(ValueError, 'missing direct cavity checks'):
            control.dependency_trace(reader, timeout=True)

    def test_cavity_usage_rejects_mixed_traces_unmeasured_fits_and_impossible_hits(self):
        with self.assertRaisesRegex(ValueError, 'missing family cavity counts'):
            control.require_plans(self.planning_report(), cavities=True)
        for change in (lambda s: s['fits'].pop('cavities'),
                       lambda s: s['fits'].update(measured=0),
                       lambda s: s['fits'].update(measured=True),
                       lambda s: s['fits']['longest']['cavities'].update(differences=1),
                       lambda s: s['running']['fit']['cavities'].update(differences=1),
                       lambda s: s['running']['fit']['cavities'].update(compared=0),
                       lambda s: s['running']['fit']['cavities'].update(compared=2),
                       lambda s: s['fits']['cavities'].update(reused=11),
                       lambda s: s['running']['fit'].pop('cavities'),
                       lambda s: s['running']['fit']['cavities'].update(requests=65),
                       lambda s: s['running']['fit']['cavities'].update(matches=64),
                       lambda s: s['running']['fit']['cavities'].update(computed=56*896+1),
                       lambda s: s['running']['fit']['cavities'].update(reused=8*896+1),
                       lambda s: s['running']['fit']['cavities'].update(reused=49)):
            reader = self.cavity_report()
            change(reader['arrivalTrace']['generation']['snapshots'][-1])
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_reject_mixed_or_unattributed_plan_samples(self):
        for change in (lambda s: s.pop('plans'), lambda s: s['fits'].update(entered=4),
                       lambda s: s['running']['plan'].update(cellX=0),
                       lambda s: s['running']['fit'].update(task=2),
                       lambda s: s['running']['fit'].update(family='trail_ruins'),
                       lambda s: s['running']['fit'].update(ageMs=2395),
                       lambda s: s['running']['fit'].update(request=2),
                       lambda s: s['running'].pop('plan'),
                       lambda s: s['secondRunning']['plan'].update(number=1),
                       lambda s: s['fits']['longest'].update(nanos=7000)):
            reader = self.planning_report()
            change(reader['arrivalTrace']['generation']['snapshots'][-1])
            with self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_fitting_releases_a_family_without_finishing_the_whole_request(self):
        reader = self.planning_report()
        prior, final = reader['arrivalTrace']['generation']['snapshots'][-2:]
        fit = final['running'].pop('fit')
        fit.pop('ageMs')
        final['fits'].update(finished=2, longest=dict(fit, nanos=2100000000))
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(detail['plans']['finished'], 0)
        self.assertEqual(detail['fits']['finished'], 2)
        final['fits']['longest']['nanos'] = prior['running']['fit']['ageMs']*1000000 - 1
        with self.assertRaises(ValueError):
            control.dependency_trace(reader, timeout=True)

    def test_finished_fit_agrees_with_sampled_parent_and_fits_within_its_clock(self):
        for change in (dict(task=2), dict(cellZ=2), dict(family='shipwrecks'), dict(nanos=1991000000)):
            reader = self.planning_report()
            for row in reader['arrivalTrace']['generation']['snapshots'][-2:]:
                row['fits']['longest'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

        reader = self.planning_report()
        row = reader['arrivalTrace']['generation']['snapshots'][-1]
        call = row['running']
        plan, fit = call.pop('plan'), call.pop('fit')
        plan.pop('ageMs')
        fit.pop('ageMs')
        row['plans'].update(finished=1, longest=dict(plan, nanos=2200000000))
        row['fits'].update(finished=2, longest=dict(fit, nanos=2100000000))
        control.dependency_trace(reader, timeout=True)
        row['fits']['longest']['nanos'] = 2200000001
        with self.assertRaisesRegex(ValueError, 'longer than finished request'):
            control.dependency_trace(reader, timeout=True)

    def test_require_current_observation_on_both_contacts(self):
        w, r, m = on_miss_pair(recontact_pair)
        with self.assertRaisesRegex(ValueError, 'missing structure plan'):
            control.require_plans(r)
        for report in (w, r):
            for row in report['arrivalTrace']['generation']['snapshots']:
                row.update(plans=dict(entered=0, finished=0), fits=dict(entered=0, finished=0))
        with self.assertRaisesRegex(ValueError, 'missing structure plan'):
            control.require_plans(r)
        for row in r['recontact']['arrivalTrace']['generation']['snapshots']:
            row.update(plans=dict(entered=0, finished=0), fits=dict(entered=0, finished=0))
        control.require_plans(r)
        control.verify_recontact(w, r, m)
        del r['recontact']['arrivalTrace']['generation']['snapshots'][0]['fits']
        with self.assertRaises(ValueError):
            control.verify_recontact(w, r, m)

    def test_report_still_running_structure_separately_from_longest_finished_attempt(self):
        _, reader, _ = on_miss_pair(lambda: trace_pair(timeout=True))
        prior, final = reader['arrivalTrace']['generation']['snapshots'][-2:]
        stage = 'minecraft:structure_starts'
        attempt = dict(number=2, task=1, x=-64, z=-85, structure='example:guard_tower')
        longest = dict(attempt, number=1, structure='example:gate', nanos=3000000)
        for row, age in ((prior, 2000), (final, 2400)):
            row.update(tasks={stage: dict(entered=1, returned=0, completed=0, threw=0, failed=0)},
                       running=dict(id=1, stage=stage, x=-64, z=-85, ageMs=age,
                                    placement=dict(attempt, ageMs=age-10)),
                       placements=dict(entered=2, finished=1, longest=longest))
        detail = control.dependency_trace(reader, timeout=True)
        self.assertEqual(longest, detail['placements']['longest'])
        self.assertEqual(dict(attempt, ageMs=2390), detail['outstanding'][0]['placement'])
        for change in (dict(task=0), dict(z=-88), dict(ageMs=2401), dict(ageMs=199),
                       dict(structure='example:other'), dict(number=1)):
            final['running']['placement'] = dict(attempt, ageMs=2390)
            final['running']['placement'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.dependency_trace(reader, timeout=True)

    def test_require_consistent_placement_counters_and_live_call(self):
        _, reader, _ = on_miss_pair()
        prior, final = reader['arrivalTrace']['generation']['snapshots'][-2:]
        stage = 'minecraft:structure_starts'
        item = dict(number=1, task=1, x=-66, z=-82, structure='example:fort', nanos=9000)
        for row in (prior, final):
            row.update(tasks={stage: dict(entered=1, returned=1, completed=0, threw=0, failed=0)},
                       slowestReturn={stage: dict(id=1, x=-66, z=-82, nanos=500000)},
                       pending=dict(stage=stage, id=1, x=-66, z=-82, ageMs=41),
                       placements=dict(entered=1, finished=1, longest=item))
        control.dependency_trace(reader)
        for invalid in (dict(entered=0, finished=0), dict(entered=1, finished=0),
                        dict(entered=1, finished=1), dict(entered=1, finished=1, longest=dict(item, nanos=9010))):
            final['placements'] = invalid
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                control.dependency_trace(reader)
        final['placements'] = prior['placements']
        final['pending']['placement'] = dict(item, ageMs=29)
        with self.assertRaises(ValueError):
            control.dependency_trace(reader)
        final['pending'].pop('placement')
        prior.pop('placements')
        with self.assertRaisesRegex(ValueError, 'missing placement'):
            control.dependency_trace(reader)

    def test_cannot_relabel_a_finished_attempt_between_observations(self):
        _, reader, _ = on_miss_pair()
        prior, final = reader['arrivalTrace']['generation']['snapshots'][-2:]
        stage = 'minecraft:structure_starts'
        item = dict(number=1, task=1, x=-66, z=-82, structure='example:fort')
        prior.update(tasks={stage: dict(entered=1, returned=0, completed=0, threw=0, failed=0)},
                     running=dict(stage=stage, id=1, x=-66, z=-82, ageMs=200, placement=dict(item, ageMs=100)),
                     placements=dict(entered=1, finished=0))
        final.update(tasks={stage: dict(entered=1, returned=1, completed=1, threw=0, failed=0)},
                     slowestReturn={stage: dict(id=1, x=-66, z=-82, nanos=350000000)},
                     placements=dict(entered=1, finished=1, longest=dict(item, nanos=150000000)))
        control.dependency_trace(reader)
        final['placements']['longest']['structure'] = 'example:other'
        with self.assertRaisesRegex(ValueError, 'finished placement'):
            control.dependency_trace(reader)

    def test_slowest_invocation_can_finish_between_polls_while_future_is_pending(self):
        _, reader, _ = trace_pair()
        before, after = reader['arrivalTrace']['generation']['snapshots'][-2:]
        stage = 'minecraft:structure_starts'
        stats = dict(entered=1, returned=1, completed=0, failed=0, threw=0)
        call = dict(id=1, x=-66, z=-82, nanos=500000)
        before.update(tasks={stage: stats}, pending=dict(stage=stage, id=1, x=-66, z=-82, ageMs=41),
                      slowestReturn={stage: call})
        after.update(tasks={stage: dict(stats, completed=1)}, slowestReturn={stage: call})
        self.assertEqual(call, control.dependency_trace(reader)['slowestReturn'][stage])
        for invalid in ({}, {stage: dict(call, nanos=-1)}, {stage: dict(call, x=0)},
                        {stage: dict(call, nanos=501000)}):
            after['slowestReturn'] = invalid
            with self.assertRaises(ValueError):
                control.dependency_trace(reader)

    def test_enforces_both_processes_and_original_deadline(self):
        summary = control.validate(*trace_pair(), require_trace=True)
        self.assertEqual([28, 37, 46], [point['tick'] for point in summary['timeline']])
        with self.assertRaises(ValueError):
            control.validate(*window_pair(), require_trace=True)
        for change in (lambda w, r, m: m.pop('arrivalTrace'),
                       lambda w, r, m: w['arrivalTrace'].update(chunkZ=-85),
                       lambda w, r, m: r['arrivalTrace'].update(closedAt=47),
                       lambda w, r, m: r['arrivalTrace']['generation'].update(radius=15),
                       lambda w, r, m: r['arrivalTrace']['generation']['snapshots'].pop(3),
                       lambda w, r, m: r['arrivalTrace']['generation']['snapshots'][1].update(overflow=True)):
            inputs = trace_pair()
            change(*inputs)
            with self.assertRaises(ValueError):
                control.validate(*inputs)

    def test_signed_offsets_and_outstanding_task_at_dependency_gap(self):
        w, r, m = trace_pair(timeout=True)
        final = r['arrivalTrace']['generation']['snapshots'][-1]
        # Home is (-70,-86). The selected area is (+4,+4) chunks away.
        cells = list(final['cells'])
        for distance in (8, 11, 12):
            cells[20*33+20+distance] = 'e'
        cells[0] = '?'
        stage = 'minecraft:structure_starts'
        final.update(cells=''.join(cells), tasks={stage: dict(entered=1, returned=0, completed=0, threw=0, failed=0)},
                     running=dict(id=1, stage=stage, ageMs=64, x=-58, z=-82))
        detail = json.loads(control.failure_detail(r).split('Reported failure ')[1])
        self.assertTrue(detail['heldTimeout'])
        deps = detail['dependencies']
        self.assertEqual(dict(tick=117, chunk=[-66, -82], directGaps=1, fullGaps=2, ringGaps=3), deps['timeline'][-1])
        self.assertTrue(deps['outstanding'][0]['inFinalGaps'])
        self.assertEqual([-58, -82, 'e'], deps['first16FinalGaps'][0])
        with self.assertRaises(ValueError):
            control.validate(w, r, m, require_trace=True)

    def test_timeout_cannot_be_reported_as_clean_with_a_retry_or_missing_reply(self):
        for change in (lambda r: r['statusReplies'].pop(),
                       lambda r: r['peerReplies'].append('held_timeout'),
                       lambda r: r['observations'][-2].update(preparing=2),
                       lambda r: r['observations'][-2]['travel']['search'].update(selected=dict(x=-1051, z=-1297)),
                       lambda r: r['preparation'][-1]['requests'][0].update(phase='full'),
                       lambda r: r['preparation'].pop(),
                       lambda r: r['observations'][-2]['travel'].update(ticketRadius=1)):
            _, report, _ = trace_pair(timeout=True)
            change(report)
            detail = json.loads(control.failure_detail(report).split('Reported failure ')[1])
            self.assertIn('traceError', detail)
            self.assertNotIn('heldTimeout', detail)


class ArrivalWindow(unittest.TestCase):
    def test_native_window_on_both_processes(self):
        control.validate(*window_pair(), require_window=True)
        with self.assertRaises((KeyError, ValueError)):
            control.validate(*worker_pair(), require_window=True)
        _, r, m = window_pair()
        w, _, _ = worker_pair()
        with self.assertRaises((KeyError, ValueError)):
            control.validate(w, r, m)

    def test_requested_radius_is_independent_of_stronger_native_tickets(self):
        w, r, m = window_pair()
        event, = control.rows(r, 'teleport-event')
        event['arrival'].update(ticketLevel=31, fullStatus='ENTITY_TICKING', entityFuture='available')
        control.validate(w, r, m, require_window=True)
        event['travel']['ticketRadius'] = True
        with self.assertRaises(ValueError):
            control.validate(w, r, m, require_window=True)

    def test_reticket_uses_the_latest_signed_center(self):
        _, r, _ = window_pair()
        event, = control.rows(r, 'teleport-event')
        event['travel']['search']['centers'].append(dict(x=-1115, z=-1361))
        r['preparation'].append(dict(r['preparation'][-1], chunks=2,
                                     arrival=dict(event['arrival'], chunkX=-70, chunkZ=-86)))
        with self.assertRaisesRegex(ValueError, 'wrong arrival chunk'):
            control.window_trace(r)
        event['arrival'].update(chunkX=-70, chunkZ=-86)
        control.window_trace(r)

    def test_ticket_matches_current_chunk_and_lifetime(self):
        for change in (lambda w, r, e: w['preparation'][0].update(ticketRadius=1),
                       lambda w, r, e: r['preparation'][0].update(arrival=e['arrival']),
                       lambda w, r, e: r['preparation'][-1].update(ticketRadius=2),
                       lambda w, r, e: r['preparation'][-1]['arrival'].update(chunkX=-65),
                       lambda w, r, e: e['travel'].update(ticketRadius=2),
                       lambda w, r, e: control.rows(r, 'landing')[0]['travel'].update(ticketRadius=1)):
            w, r, m = window_pair()
            change(w, r, control.rows(r, 'teleport-event')[0])
            with self.assertRaises(ValueError):
                control.validate(w, r, m, require_window=True)

    def test_visible_and_entity_masks_must_cover_approved_center(self):
        for change in [dict(cells='f'*24), dict(entityFuture='assumed'), dict(entityMask=1 << 25),
                       dict(visibleMask=1 << 13), dict(entityMask=1 << 11), dict(chunkZ=82),
                       dict(center='absent')]:
            w, r, m = window_pair()
            control.rows(r, 'teleport-event')[0]['arrival'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.validate(w, r, m)

    def test_failure_diagnostic_keeps_last_native_state(self):
        _, reader, _ = window_pair()
        reader['passed'] = False
        end = control.rows(reader, 'teleport-event')[0]
        end.update(why='return-failed', tick=118)
        end['travel'].update(pending=False, outcome='timeout')
        result = json.loads(control.failure_detail(reader).split('Reported failure ')[1])
        self.assertEqual('absent', result['centerChanges'][0][2])
        self.assertEqual(['minecraft:biomes', 32, 'BLOCK_TICKING'], result['centerChanges'][-1][2:])
        self.assertEqual('pending', result['finalPending']['arrival']['fullFuture'])


class SpawnStatus(unittest.TestCase):
    def test_current_cold_contact_has_one_budget_across_priority_changes(self):
        writer, reader, _ = cold_pair()
        for report in (writer, reader):
            report.update(skyweave_compat='0.59.0-prison-dev.5', skyweave_prison='0.2.2-prison-dev.5',
                          preparationTicks=600)
            samples = control.rows(report, 'priority')
            for sample in samples:
                sample['travel']['ticksLeft'] += 500
            control.priority_trace(report)
            samples[-1]['travel']['ticksLeft'] = 600
            with self.assertRaises(ValueError):
                control.priority_trace(report)
            report['preparationTicks'] = 100
            with self.assertRaisesRegex(ValueError, 'wrong contact budget'):
                control.priority_trace(report)
            self.assertEqual(100, control.preparation_ticks(report, dict(mainCenterLoaded=True)))


    def test_exterior_checks_fast_results_replaced_jobs_and_stop(self):
        def work(i):
            return dict(submission=i, cavities=dict(requests=0), sinks=dict(entered=0))

        completed = dict(lastStep='EXTERIOR')
        first = dict(chunks=0, providerStep='EXTERIOR', previewWork=work(1))
        second = dict(chunks=0, previewWork=dict(work(2), previous=work(1)))
        active = dict(chunks=1, previewWork=work(2))
        search = dict(previews=2, predictions=[completed, completed.copy()])
        evidence = dict(why='prediction', travel=dict(search=search))
        proof = dict(observations=[evidence], preparation=[first, second, active])
        release = dict(lastPreview=dict(submission=2, run=work(2)))
        pair = dict(proof, recontact=proof, taskRelease=[release, release])
        control.exterior_previews(pair)
        for obj, key, value in ((first, 'providerStep', 'OWNER'), (completed, 'lastStep', 'RIVER'),
                                (second['previewWork']['previous']['sinks'], 'entered', 1),
                                (active['previewWork']['cavities'], 'requests', 3),
                                (release['lastPreview']['run']['sinks'], 'entered', 2)):
            old = obj[key]
            obj[key] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                control.exterior_previews(pair)
            obj[key] = old
        del completed['lastStep']
        with self.assertRaisesRegex(ValueError, 'missing exterior result'):
            control.exterior_previews(pair)

    def test_exterior_is_a_separate_operation_path(self):
        rows = [dict(predictions=0, previewStage='running', providerStep=step)
                for step in ('DISPATCH', 'EXTERIOR', 'EXTERIOR')]
        proof = dict(previewSteps='operations-v1', preparation=rows)
        control.provider_steps(proof, required=True)
        rows[-1]['providerStep'] = 'OWNER'
        with self.assertRaisesRegex(ValueError, 'mixed exterior'):
            control.provider_steps(proof)

    def test_deferred_preview_and_retirement(self):
        for late in (True, False):
            control.validate(*worker_pair(late), require_worker=True)
        with self.assertRaisesRegex(ValueError, 'worker evidence'):
            control.validate(*cold_pair(), require_worker=True)
        with self.assertRaisesRegex(ValueError, 'priority trace'):
            control.validate(*worker_pair(), require_priority=True)

    def test_worker_requires_unbroken_pending_ticks_and_single_dispatch(self):
        for change in (lambda samples: samples.pop(3), lambda samples: samples[0].update(previewStage='idle'),
                       lambda samples: samples[3].update(examined=1), lambda samples: samples[10].update(chunks=3),
                       lambda samples: samples[4].update(predictions=9), lambda samples: samples[4].update(ticksLeft=97),
                       lambda samples: samples[5].update(elapsedMs=0),
                       lambda samples: samples[10].update(requests=[
                           dict(phase='dispatching', started=73, returned=-1, settled=-1)])):
            w, r, m = worker_pair()
            change(r['preparation'])
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.validate(w, r, m, require_worker=True)

    def test_native_wait_ends_before_approval_and_no_earlier_timing_changes(self):
        w, r, m = worker_pair()
        r['preparation'][-2]['requests'] = [dict(phase='native', started=100, returned=203, settled=-1)]
        r['preparation'][-1].update(readiness='awaiting-entities', requests=[
            dict(phase='full', started=100, returned=203, settled=7700)])
        control.validate(w, r, m, require_worker=True)
        control.rows(r, 'teleport-event')[0]['travel']['requests'][0].update(settled=8000)
        with self.assertRaisesRegex(ValueError, 'different request'):
            control.validate(w, r, m, require_worker=True)

    def test_worker_cannot_skip_or_change_a_result(self):
        for change in (
            lambda report, steps: report['observations'].remove(steps[1]),
            lambda report, steps: steps[0]['travel']['search'].update(pending=dict(x=0, z=0)),
            lambda report, steps: steps[1].update(tick=steps[0]['tick']),
            lambda report, steps: steps[2]['travel'].update(requests=[{}]),
            lambda report, steps: steps[2]['travel']['search'].update(examined=1),
            lambda report, steps: steps[3]['travel']['search']['predictions'][-1].update(providerNanos=-1),
            lambda report, steps: steps[4].update(operator=True),
            lambda report, steps: steps[6]['travel'].update(ticksLeft=1),
            lambda report, steps: steps[7]['travel']['requests'][0].update(returned=6),
            lambda report, steps: control.rows(report, 'teleport-event')[0]['travel']['requests'][0].update(
                started=300, returned=100),
        ):
            with self.subTest(change=change):
                w, r, m = worker_pair()
                change(r, control.rows(r, 'prediction'))
                with self.assertRaises(ValueError):
                    control.validate(w, r, m, require_worker=True)

    def test_cancel_releases_authority_even_with_an_outstanding_prediction(self):
        w, r, m = worker_pair(True)
        control.actors(w, 'CANCEL_HELD')[0]['travel']['requests'] = [
            dict(phase='native', started=1, returned=2, settled=-1)]
        with self.assertRaisesRegex(ValueError, 'cancellation'):
            control.validate(w, r, m, require_worker=True)

    def test_priority_trace_binds_cancellation_and_cold_arrival(self):
        control.validate(*cold_pair(), require_priority=True)
        with self.assertRaisesRegex(ValueError, 'priority trace'):
            control.validate(*pair(), require_priority=True)

    def test_no_premature_ticket_or_inspection(self):
        for fields in (dict(ticksLeft=100), dict(destination='-1115, 375, -1361'),
                       dict(readiness='ready'), dict(pending=False)):
            w, r, m = cold_pair()
            control.rows(w, 'priority')[1]['travel'].update(fields)
            with self.subTest(fields=fields), self.assertRaises(ValueError):
                control.validate(w, r, m, require_priority=True)
        for fields in (dict(examined=1), dict(selected=dict(x=0, z=0)), dict(chunks=1), dict(batches=3)):
            w, r, m = cold_pair()
            control.rows(r, 'priority')[0]['travel']['search'].update(fields)
            with self.subTest(fields=fields), self.assertRaises(ValueError):
                control.validate(w, r, m, require_priority=True)

    def test_no_skipped_probe_or_changed_prediction(self):
        w, r, m = cold_pair()
        r['observations'].remove(control.rows(r, 'priority')[2])
        with self.assertRaises(ValueError):
            control.validate(w, r, m, require_priority=True)
        w, r, m = cold_pair()
        control.rows(w, 'priority')[-1]['travel']['search']['priority'][1]['dry'] = True
        with self.assertRaises(ValueError):
            control.validate(w, r, m, require_priority=True)
        w, r, m = cold_pair()
        control.rows(r, 'teleport-event')[0]['travel']['search']['priority'] = []
        with self.assertRaises(ValueError):
            control.validate(w, r, m, require_priority=True)

    def test_timeout_is_diagnostic_only(self):
        w, r, m = cold_pair()
        self.assertEqual('', control.failure_detail(r))
        r['passed'] = False
        event = control.rows(r, 'teleport-event')[0]
        event.update(why='return-failed', tick=118)
        event['travel'].update(pending=False, outcome='timeout')
        detail = control.failure_detail(r)
        self.assertIn('"outcome": "timeout"', detail)
        self.assertIn('"lastSample": 20', detail)
        with self.assertRaises(ValueError):
            control.validate(w, r, m, require_priority=True)

    def test_failed_reader_preserves_observed_real_time_and_ticks(self):
        w, r, m = cold_pair()
        r['passed'] = False
        end = control.rows(r, 'teleport-event')[0]
        end.update(why='return-failed', tick=118, elapsedMs=8522)
        end['travel'].update(pending=False, outcome='timeout')
        steps = control.rows(r, 'priority')
        for row, elapsed in zip(steps, [2793, 2845, 2914, 6966], strict=True):
            row.update(elapsedMs=elapsed)
        result = json.loads(control.failure_detail(r).split('Reported failure ')[1])
        self.assertEqual(dict(firstTick=17, lastTick=20, elapsedMs=4173), result['previewToFirstTicket'])
        self.assertEqual(dict(firstTick=20, lastTick=118, ticksLeftAtSample=97, elapsedMs=1556),
                         result['firstTicketToFailure'])
        with self.assertRaises(ValueError):
            control.validate(w, r, m, require_priority=True)

    def test_failed_worker_without_ticket_does_not_invent_terrain_duration(self):
        _, r, _ = worker_pair()
        r['passed'] = False
        end = control.rows(r, 'teleport-event')[0]
        end.update(why='return-failed', tick=118)
        end['travel'].update(pending=False, outcome='timeout')
        r['observations'].remove(control.rows(r, 'prediction')[-1])
        end['travel']['search'] = control.rows(r, 'prediction')[-1]['travel']['search']
        result = json.loads(control.failure_detail(r).split('Reported failure ')[1])
        self.assertEqual(dict(firstTick=17, lastTick=118), result['previewToFailure'])
        self.assertNotIn('firstTicketToFailure', result)

    def test_personal_packets_and_cold_transfer(self):
        control.validate(*pair())

    def test_no_staged_visit_remote_query_or_cross_player_credit(self):
        for why, fields in [('spawn-sampled', dict(mainCenterLoaded=True)),
                            ('spawn-sampled', dict(block='0, 80, 0')),
                            ('ask-status', dict(operator=True)),
                            ('status-complete', dict(messages='[]')),
                            ('status-complete', dict(preparing=3))]:
            data = pair()
            control.rows(data[0], why)[0].update(fields)
            with self.subTest(why=why, fields=fields), self.assertRaises(ValueError):
                control.validate(*data)
        for change in (dict(setup={}), dict(peerReplies=['visited']), dict(statusReplies=['eligible'])):
            w, r, m = pair()
            with self.assertRaises(ValueError):
                control.validate(dict(w, **change), r, m)

    def test_cold_target_requires_loaded_entities_and_unchanged_deadline(self):
        for key, field, value in [('destinationState', 'entitiesLoaded', False),
                                  ('destinationState', 'chunkX', -65), ('travel', 'ticksLeft', 99),
                                  ('travel', 'readiness', 'awaiting-entities')]:
            data = pair()
            control.rows(data[1], 'teleport-event')[0][key][field] = value
            with self.assertRaises(ValueError):
                control.validate(*data)
        w, r, m = pair()
        for change in (dict(pid=12), dict(passed=False), dict(actualServerStopped=False), dict(remainingPlayers=1)):
            with self.assertRaises(ValueError):
                control.validate(w, dict(r, **change), m)
