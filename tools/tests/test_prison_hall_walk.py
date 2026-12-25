# SPDX-License-Identifier: Apache-2.0
"""Synthetic control traces. Only the supervisor can supply actual input and frames."""
from copy import deepcopy
import hashlib
import json
import math
from pathlib import Path
import unittest
from unittest.mock import patch

from test_prison_contact import ACTOR, TEXT as CONTACT_TEXT, contact, walk
from prison_doors import instructions
import prison_hall_walk as hall


TEXT = {**CONTACT_TEXT, hall.RESULT: 'Prison authoring: %s', hall.GUIDE: 'Prison guide · %s'}


def guide_frames(path, checks, room=None):
    page = '/skyweave prison guide rooms 213 97 726 lower'
    out, back = page+' hall', page+' hall back'
    middle, upper = (page.replace('lower', f) for f in ('middle', 'upper'))
    lines = ['Lower rooms at Y55. Face south at Y49.', 'Entry to hall  Hall to entry  Middle  Upper',
             'Left stair at 233 49 758  Climb to Y55', 'Showers  249 55 729', 'Restroom  249 55 742',
             'Dormitory  249 55 770', 'Right stair at 193 49 758  Climb to Y55',
             'Checkpoint  177 55 727', 'Guard room  177 55 739', 'Radial cells  177 55 770']
    links = {'Entry to hall': out, 'Hall to entry': back, 'Middle': middle, 'Upper': upper}
    for number, line in enumerate(lines[3:6]+lines[7:10], 1):
        links[line] = f'{page} {number}'
    outward = ['Court entry to ground hall', *instructions(path), 'Hall to entry', page]
    inward = ['Ground hall to court entry', *instructions(path[::-1]), 'Entry to hall', page]
    frames = []
    docs = [
            ('page', page, lines, links),
            ('out', out, outward, {'Hall to entry': back, page: page}),
            ('back', back, inward, {'Entry to hall': out, page: page})]
    clicks = [('Entry to hall', 8), ('Hall to entry', 1), (page, 0)]
    if room:
        docs += [('rooms', page, lines, links.copy()),
                 ('room-out', page+' 2', ['Ground hall to Restroom', *instructions(room), 'Show return route', page],
                  {'Show return route': page+' 2 back', page: page}),
                 ('room-back', page+' 2 back', ['Restroom to ground hall', *instructions(room[::-1]),
                                                'Show outward route', page],
                  {'Show outward route': page+' 2', page: page})]
        clicks += [('Restroom  249 55 742', 5), ('Show return route', 1), (page, 0)]
    for name, command, rows, targets in docs:
        checks.append('actual-iris-state-hall-'+name)
        now = 350+len(frames)*7
        body = '\n'.join(rows)
        frames.append(dict(name=name, command=command[1:], links=targets, body=body, text=TEXT[hall.RESULT] % body,
                           visibleLines=10, chatWidth=320, scroll=0, lineWidths=[251]*len(rows),
                           sent=now-3, added=now-2, captured=now, clientTick=now+66, fov=70, guiScale=5,
                           x=215.5, feetY=97, z=726.5, yaw=90, pitch=18,
                           irisEnabled=False, irisActive=False, irisError='Optional.empty',
                           frameSha256=hashlib.sha256(name.encode()).hexdigest()))
    for i, (label, row) in enumerate(clicks):
        frame = frames[i]
        tick = frame['captured']
        action = dict(opened=tick+1, clicked=tick+2, closed=tick+4, width=480, height=300,
                      lineHeight=9, scale=1., label=label, draft=frame['links'][label],
                      key='escape' if i==len(clicks)-1 else 'enter', x=42, y=260-9*(row+.5), row=row)
        frame['interaction'] = action
        if i not in (0,3):
            route = path if i<3 else room
            if i in (2,5):
                route = route[::-1]
            lines = docs[i][2][2:-2]
            legs = [leg for line in lines for leg in line.split(' | ')]
            action['moves'] = []
            for n, (start, end) in enumerate(zip(route, route[1:])):
                turn = 'End of route.' if n==len(legs)-1 else 'Then '+legs[n+1].split('  ')[0].lower()+'.'
                a, b = (' '.join(map(str, pos)) for pos in (start, end))
                hint = f'Move {n+1} of {len(legs)}\nStart at {a}\nStop at {b}\n{turn}'
                r = len(lines)+1-n//2
                action['moves'].append(dict(row=r, x=61+120*(n%2), y=260-9*(r+.5), hint=hint))
    checks.append('native-hall-directions')
    return frames


def hall_walk(restroom=False, *, court_brake=False):
    report = walk()
    before, after = report['views']
    before['clientTick'], after['clientTick'] = 290, 410
    first, last = [{k: v['status'][k] for k in ('key', 'added')} for v in (before, after)]
    before['exitReplies'] = [first]
    after['exitReplies'] = [first, dict(key='skyweave_prison.travel.unvisited', added=263), last]
    report['renderProviders'] = dict(iris='test', sodium='test', veil='test')
    checks = report['checks']
    retirement = ['client-ceiling-cache-retired', 'native-world-and-integrated-server-retired', 'native-contact-views']
    for k in retirement:
        checks.remove(k)
    legs = []
    report['hallWalk'] = dict(actor=ACTOR, world=after['status']['world'], provider=after['status']['provider'],
                              complete=True, legs=legs)
    path = [(215,97,726),(215,97,728),(209,97,728),(209,85,710),(217,85,710),(217,73,726),
            (209,73,726),(209,61,710),(217,61,710),(217,49,726),(217,49,728),(213,49,728),(213,49,730)]
    room = [(213,49,730),(213,49,758),(233,49,758),(233,55,766),(241,55,766),
            (247,55,766),(247,55,742),(249,55,742)] if restroom else None
    report['hallWalk']['guide'] = guide_frames(path, checks, room)
    if restroom:
        report['hallWalk']['detour'] = 'lower-2'
        path += room[1:]+[(252,55,742),(252,55,740)]
    path += path[-2::-1]
    scenes = hall.EXTENDED_SCENES if restroom else hall.SCENES
    tick = 660 if restroom else 634
    for i, (a,b) in enumerate(zip(path,path[1:])):
        x,y,z = a
        length = abs(b[0]-x)+abs(b[2]-z)
        dx,dz = (b[0]-x)//length,(b[2]-z)//length
        rows = []
        yaw = {(0,1):0, (0,-1):180, (1,0):-90, (-1,0):90}[dx,dz]
        leg = {'from': ', '.join(map(str,a)), 'to': ', '.join(map(str,b)), 'yaw': yaw,
               'pitch': 10 if y == b[1] else -23 if y < b[1] else 35, 'samples': rows}
        legs.append(leg)
        if i in scenes:
            name = scenes[i]
            if name == 'stall':
                leg['pitch'] = 22
                leg.update(clientFixture=hall.STALL.copy(), serverFixture=hall.STALL.copy())
            if name == 'wash':
                leg.update(clientCounter=deepcopy(hall.COUNTER), serverCounter=deepcopy(hall.COUNTER))
            checks.append('actual-iris-state-hall-'+name)
            leg['view'] = dict(name=name, sample=5, fov=70, guiScale=5, irisEnabled=False, irisActive=False,
                               clientTick=tick+4, yaw=yaw, pitch=leg['pitch'],
                               irisError='Optional.empty', frameSha256=hashlib.sha256(name.encode()).hexdigest())
            if name == 'stall':
                leg['view']['target'] = '252, 55, 739'
        # A capture at sample five needs one more idle tick to arm input.
        last_forward = length*5 - (3 if court_brake and i == 27 else 1)
        steps = [0]*(6 if i in scenes else 5) + list(range(1, last_forward+1))
        steps.extend(min(length*5, last_forward+n) for n in range(1, 11))
        for step in steps:
            distance = step/5
            height = y
            if y != b[1]:
                run = distance if y < b[1] else length-distance
                offset = {209: 1, 217: 2, 233: 0}[x]
                height = min(y,b[1]) + min(abs(y-b[1]), max(0, round(2*(run-offset))/2))
            pos = [x+.5+dx*distance, height, z+.5+dz*distance]
            rows.append([0 < step <= last_forward, *pos, tick, True, *pos, tick+10, True])
            tick += 1
    report['ticks'] = tick+3
    checks.extend(['native-hall-round-trip', *retirement])
    return report


def with_stalls(*, court_brake=False):
    doc = hall_walk(True, court_brake=court_brake)
    if court_brake:
        doc['hallWalk']['courtBrake'] = 'last-tread-v1'
    walk = doc['hallWalk']
    walk['stallSurvey'] = True
    lines = []
    for x, z, end_x, end_z in [(252, 742, 256, 742), (252, 742, 252, 740), (256, 742, 256, 740)]:
        lines.append({'from': f'{x}, 55, {z}', 'to': f'{end_x}, 55, {end_z}', 'clear': True,
                      'drySupport': [f'{i}, 54, {j}' for i in range(x, end_x+1) for j in range(z, end_z-1, -1)]})
    walls = [f'{x}, {y}, {z}' for x in (251, 255, 258) for y in (55, 56, 57) for z in (739, 740, 741)]
    stalls = [dict(hall.STALL, at=f'{x}, 55, 739', firstHit=f'{x}, 55, 739', face='south',
                   depth=.875, height=1.62-2.625*math.tan(math.radians(22)), outline=[1, .5, .5])
              for x in (252, 256)]
    survey = dict(approaches=lines, partitions=walls, stalls=stalls)
    walk['legs'][20].update(clientSurvey=survey, serverSurvey=deepcopy(survey))
    return doc


def partial_walk(index, count, *, court_brake=False):
    doc = with_stalls(court_brake=court_brake)
    walk = doc['hallWalk']
    walk['complete'] = False
    legs = walk['legs']
    del legs[index+1:]
    leg = legs[-1]
    del leg['samples'][count:]
    if count < 5:
        leg.pop('view', None)
    if not count:
        for k in list(leg):
            if k.startswith(('server', 'client')):
                del leg[k]
    checks = doc['checks']
    del checks[checks.index('native-hall-directions')+1:]
    checks.extend('actual-iris-state-hall-'+r['view']['name'] for r in legs if 'view' in r)
    doc.update(passed=False, phase=16, windowActive=True, clientDimension='skyweave_prison:labyrinth',
               screen='none', overlay='none', capturePending=False, phaseTicks=sum(len(r['samples']) for r in legs))
    return doc


def with_guide_chat(doc):
    walk = doc['hallWalk']
    walk.update(guideChat='draws-v1', guideKey=hall.GUIDE)
    prior = 0
    for frame in walk['guide']:
        frame['text'] = TEXT[hall.GUIDE] % frame['body']
        count = len(frame['lineWidths'])
        frame['closedGuide'] = dict(tick=frame['captured'], focused=False, capacity=10,
                                    current=[1]*count, previous=[0]*min(prior, 10-count))
        frame['openGuide'] = dict(tick=frame['interaction']['opened'], focused=True, capacity=20,
                                  current=[1]*count, previous=[1]*prior)
        prior = count
    return doc


def with_stall_control(doc):
    walk = doc['hallWalk']
    walk['stallControl'] = 'north-v1'
    leg = walk['legs'][20]
    for side in ('clientSurvey', 'serverSurvey'):
        for row in leg[side]['stalls']:
            row.update(unchanged=True, outline=[.625, .625, 1.1875], northOutline=[1.1875, .625, .625])
    return doc


class HallWalkTest(unittest.TestCase):
    def setUp(self):
        self.doc = hall_walk()
        guides = {row['name']: row['body'] for row in self.doc['hallWalk']['guide']}
        self.proofs = [dict(seed=42, profile=self.doc['profile'], doorWalks={'hall-97': dict(guides)},
                            returnSurvey={'97':dict(exit='213, 97, 726', turns=0, radius=24)}) for _ in range(2)]
        # Dedicated report integrity is the responsibility of prison_doors.compare.
        self.compare = self.enterContext(patch.object(hall, 'compare'))

    def validate(self, doc):
        contact.validate(doc, TEXT, hall=self.proofs)

    def test_pack_hall_requires_matching_prior_fingerprint_on_both_boots(self):
        doc = json.loads(json.dumps(self.doc).replace(contact.PROFILE, contact.COURT_PROFILE_8))
        doc['constructionVersion'] = 8
        walk = doc['hallWalk']
        for frame in doc['views'] + walk['guide'] + [leg['view'] for leg in walk['legs'] if 'view' in leg]:
            frame['fov'] = 90
        for proof in self.proofs:
            proof.update(constructionVersion=8, profile=doc['profile'], construction7Profile=contact.PACK_PREVIOUS)
        self.validate(doc)
        for proof in self.proofs:
            proof['construction7Profile'] = contact.PROFILE
            with self.assertRaisesRegex(ValueError, 'wrong contact run'):
                self.validate(doc)
            proof['construction7Profile'] = contact.PACK_PREVIOUS

    def turn_walk(self, linked=False):
        doc = with_guide_chat(with_stall_control(with_stalls(court_brake=True)))
        walk = doc['hallWalk']
        walk['turnChecks'] = 'feet-v1'
        legs = walk['legs']
        for index, leg in enumerate(legs):
            frame, start = ((1, 0) if index < 12 else (4, 12) if index <= 19 else
                            (5, 23) if index < 30 else (2, 30))
            guide = walk['guide'][frame]
            lines = guide['body'].splitlines()
            command = guide['command']
            links = {'Full route': '/'+command, hall.PAGE: hall.PAGE}
            label = 'Check again'
            if index == 19:
                turn = ['Arrived at 249 55 742']
                label = lines[-2]
                links[label] = guide['links'][label]
            else:
                links[label] = '/'+command+' next'
                if index < start:
                    turn = ['Off the planned line. Check the full route.']
                else:
                    hint = guide['interaction']['moves'][index-start]['hint'].splitlines()
                    turn = [hint[0], lines[2+(index-start)//2].split(' | ')[(index-start)%2], hint[-1]]
            body = '\n'.join([lines[0], *turn, label+'  Full route', hall.PAGE])
            leg['turnCheck'] = dict(tick=leg['samples'][0][9], command=command+' next',
                                    key=hall.GUIDE, links=links, body=body)

        if not linked:
            return doc
        walk['moveLinks'] = 'draft-v1'
        for frame in walk['guide']:
            action = frame['interaction']
            if 'moves' not in action:
                continue
            lines = frame['body'].splitlines()
            lines[-2] += '  Next move'
            frame['body'] = '\n'.join(lines)
            frame['text'] = TEXT[hall.GUIDE] % frame['body']
            draft = '/'+frame['command']+' next'
            frame['links']['Next move'] = draft
            action['nextMove'] = dict(row=1, x=146, y=260-9*1.5, label='Next move',
                                      draft=draft, clicked=action['clicked'])
            action['clicked'] += 1
        for index, leg in enumerate(legs):
            if index in (0, 12, 19, 20, 21, 22, 23, 30):
                continue
            check = leg['turnCheck']
            other = walk['guide'][2 if index < 12 else 5 if index < 19 else 4 if index < 30 else 1]
            opposite = other['command']
            check['body'] = check['body'].replace('Check again', 'Check again  Turn back')
            check['links']['Turn back'] = '/'+opposite+' next'
            n = (12 if index < 12 else 19 if index < 19 else 30 if index < 30 else 42)-index
            rows = other['body'].replace(' | ', '\n').splitlines()
            tip = other['interaction']['moves'][n]['hint'].splitlines()
            check['reverse'] = dict(
                command=opposite+' next', key=hall.GUIDE, tick=check['tick'],
                body='\n'.join([rows[0], tip[0], rows[2+n], tip[-1], 'Check again  Turn back  Full route', hall.PAGE]),
                links={'Full route': '/'+opposite, 'Check again': '/'+opposite+' next',
                       'Turn back': '/'+check['command'], hall.PAGE: hall.PAGE})
        return doc

    def test_next_move_drafts_and_both_directions_at_every_interior_turn(self):
        doc = self.turn_walk(linked=True)
        walk = doc['hallWalk']
        check = walk['legs'][3]['turnCheck']
        reverse = check['reverse']
        frame = walk['guide'][4]
        draft = frame['interaction']['nextMove']
        def verify():
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)

        verify()
        self.assertEqual(34, sum('reverse' in leg['turnCheck'] for leg in walk['legs']))
        for obj, key, bad in ((draft, 'draft', '/'+frame['command']), (draft, 'clicked', frame['interaction']['clicked']),
                              (draft, 'row', 0), (draft, 'x', 31), (frame['links'], 'Next move', draft['draft']+' back'),
                              (frame, 'body', frame['body'].replace('Next move', 'Continue')),
                              (check['links'], 'Turn back', check['links']['Check again']),
                              (reverse, 'tick', reverse['tick']+1), (reverse, 'command', check['command']),
                              (reverse, 'body', check['body']), (reverse['links'], 'Turn back', 'unrelated'),
                              (walk['legs'][21]['turnCheck'], 'reverse', reverse)):
            with self.subTest(key=key), patch.dict(obj, {key:bad}), self.assertRaises(ValueError):
                verify()
        for proof in self.proofs:
            row = proof['doorWalks']['hall-97']
            for name in ('out', 'back'):
                item = next(x for x in walk['guide'] if x['name'] == name)
                row[name] = item['body']
                row[name+'Next'] = item['command']+' next'
        verify()
        del walk['moveLinks']
        with self.assertRaises(ValueError):
            verify()

    def test_next_turns_follow_delivered_routes_and_leave_the_stalls_off_route(self):
        doc = self.turn_walk()
        walk = doc['hallWalk']
        legs = walk['legs']

        def verify():
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)

        verify()
        for i, field, bad in ((0, 'key', hall.RESULT), (3, 'body', legs[7]['turnCheck']['body']),
                              (14, 'command', hall.PAGE[1:]+' 2 back next'), (19, 'links', {}),
                              (20, 'body', legs[23]['turnCheck']['body']), (27, 'tick', 1),
                              (41, 'command', hall.PAGE[1:]+' hall next')):
            check = legs[i]['turnCheck']
            with self.subTest(leg=i), patch.dict(check, {field: bad}), self.assertRaisesRegex(ValueError, 'turn check'):
                verify()
        del legs[23]['turnCheck']
        with self.assertRaisesRegex(ValueError, 'missing or misplaced'):
            verify()
        del walk['turnChecks']
        with self.assertRaisesRegex(ValueError, 'missing or misplaced'):
            verify()

    def test_guide_history_and_closed_hud(self):
        self.validate(with_guide_chat(self.doc))
        doc = with_guide_chat(with_stalls())

        def verify(trace):
            contact.validate(trace, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)

        verify(doc)
        for key, field, value in (
                ('closedGuide', 'previous', [0, 1]), ('closedGuide', 'previous', [False, False]),
                ('openGuide', 'previous', [1]*7), ('openGuide', 'previous', [1]*7+[0]),
                ('closedGuide', 'current', [1]*7), ('openGuide', 'current', [1]*7+[2]),
                ('closedGuide', 'capacity', 8), ('openGuide', 'capacity', 8),
                ('openGuide', 'focused', 1), ('closedGuide', 'focused', True),
                ('openGuide', 'tick', doc['hallWalk']['guide'][-1]['interaction']['clicked']),
                ('closedGuide', 'tick', doc['hallWalk']['guide'][-1]['captured']-1)):
            changed = deepcopy(doc)
            draw = changed['hallWalk']['guide'][-1][key]
            draw[field] = value
            if field == 'capacity':
                draw['previous'] = []
            with self.subTest(key=key, field=field, value=value), self.assertRaisesRegex(ValueError, 'guide'):
                verify(changed)

    def test_guide_chat_format_bound_to_translation_and_each_pass(self):
        doc = with_guide_chat(self.doc)
        for field in ('guideChat', 'guideKey', 'closedGuide', 'openGuide'):
            changed = deepcopy(doc)
            walk = changed['hallWalk']
            del (walk if field in walk else walk['guide'][1])[field]
            with self.subTest(field=field), self.assertRaisesRegex(ValueError, 'guide'):
                self.validate(changed)
        for frame in doc['hallWalk']['guide']:
            del frame['closedGuide'], frame['openGuide']
        del doc['hallWalk']['guideChat']
        self.validate(doc)  # observation disabled
        doc['hallWalk']['guide'][0]['text'] = TEXT[hall.RESULT] % doc['hallWalk']['guide'][0]['body']
        with self.assertRaisesRegex(ValueError, 'translation'):
            self.validate(doc)

    def test_version_eight_requires_the_tank_against_the_wall_and_matching_proofs(self):
        source = with_stall_control(with_stalls())
        doc = json.loads(json.dumps(source).replace(contact.PROFILE, 'b'*64))
        doc['constructionVersion'] = 8
        walk = doc['hallWalk']
        leg = walk['legs'][20]
        proofs = [dict(p, constructionVersion=8, profile=doc['profile'], construction7Profile=contact.PROFILE)
                  for p in self.proofs]

        def verify(pair):
            contact.validate(doc, TEXT, hall=pair, require_restroom=True, require_stalls=True)

        with self.assertRaisesRegex(ValueError, 'invalid stall control'):
            verify(proofs)
        walk['stallControl'] = 'south-v1'
        for name in ('clientFixture', 'serverFixture'):
            leg[name]['facing'] = 'north'
        for name in ('clientSurvey', 'serverSurvey'):
            for stall in leg[name]['stalls']:
                stall['facing'] = 'north'
                stall['southOutline'] = stall['outline']
                stall['outline'] = stall.pop('northOutline')
        verify(proofs)
        for pair in (self.proofs, [proofs[0], self.proofs[1]], [proofs[0], dict(proofs[1], profile='d'*64)]):
            with self.assertRaisesRegex(ValueError, 'wrong contact run'):
                verify(pair)
        for name in ('clientSurvey', 'serverSurvey'):
            for stall in leg[name]['stalls']:
                stall['outline'], stall['southOutline'] = stall['southOutline'], stall['outline']
        with self.assertRaisesRegex(ValueError, 'tank faces aisle'):
            verify(proofs)

    def test_stall_control_needs_mirrored_native_profiles_and_unchanged_blocks(self):
        doc = with_stalls()
        walk = doc['hallWalk']
        leg = walk['legs'][20]
        walk['stallControl'] = 'north-v1'

        def verify():
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)

        with self.assertRaisesRegex(ValueError, 'opposite stall control'):
            verify()
        with_stall_control(doc)
        verify()
        self.assertEqual(hall.stall_profiles(walk)[0]['northOutline'], [1.1875, .625, .625])
        for side in ('clientSurvey', 'serverSurvey'):
            leg[side]['stalls'][1]['unchanged'] = False
        with self.assertRaisesRegex(ValueError, 'opposite stall control'):
            verify()
        for side in ('clientSurvey', 'serverSurvey'):
            leg[side]['stalls'][1].update(unchanged=True, northOutline=[.625, .625, 1.1875])
        with self.assertRaisesRegex(ValueError, 'opposite stall control'):
            verify()
        del walk['stallControl']
        with self.assertRaisesRegex(ValueError, 'unmarked stall control'):
            verify()

    def test_final_tread_release_only_on_court_descent(self):
        doc = with_stalls()
        walk = doc['hallWalk']
        walk['courtBrake'] = 'last-tread-v1'
        with self.assertRaisesRegex(ValueError, 'wrong hall braking point'):
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)
        # Forward ends at 0.6 remaining. The next two samples coast to the turn.
        doc = with_stalls(court_brake=True)
        walk = doc['hallWalk']
        contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)
        del walk['courtBrake']
        with self.assertRaisesRegex(ValueError, 'wrong hall braking point'):
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)
        walk['courtBrake'] = 'unknown'
        with self.assertRaisesRegex(ValueError, 'invalid court brake'):
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)
        walk['courtBrake'] = 'last-tread-v1'
        walk['legs'][2]['samples'][-11][0] = False
        with self.assertRaisesRegex(ValueError, 'wrong hall braking point'):
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)

    def test_native_stall_checks_require_both_sides_and_both_chunks(self):
        doc = with_stalls()
        contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)
        with self.assertRaisesRegex(ValueError, 'missing stall survey'):
            contact.validate(hall_walk(True), TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)
        stall = doc['hallWalk']['legs'][20]
        stall['serverSurvey']['approaches'][2]['clear'] = False
        with self.assertRaisesRegex(ValueError, 'different restroom surveys'):
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True)

    def test_combined_controls_follow_both_sides_through_the_court_turn(self):
        doc = with_guide_chat(with_stall_control(with_stalls(court_brake=True)))
        contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)
        walk = doc['hallWalk']
        trace = hall.court_descent(walk)
        self.assertAlmostEqual(trace['releaseRemaining'], .6)
        self.assertEqual(trace['coastSamples'], 10)
        # The second coast tick is grounded within 0.20 blocks of center.
        self.assertEqual(trace['stableSamples'], 9)
        self.assertEqual(trace['lastForwardTick'], walk['legs'][27]['samples'][-11][4])
        # A checkpoint can record the last forward tick without yet
        # witnessing the first coast tick. Never infer that key transition.
        for count in (0, 41, 42, 43, 51):
            partial = with_guide_chat(with_stall_control(partial_walk(27, count, court_brake=True)))
            detail = contact.hall_progress(partial, TEXT, self.proofs, require_stalls=True)
            self.assertEqual(detail['settled'], 27)
            descent = detail['courtDescent']
            if not count:
                self.assertIsNone(descent)
            elif count <= 42:
                self.assertNotIn('lastForwardTick', descent)
            else:
                self.assertEqual(descent['coastSamples'], count-42)
                self.assertAlmostEqual(descent['releaseRemaining'], .6)

    def test_turn_must_happen_on_first_eligible_paired_landing(self):
        doc = with_stalls(court_brake=True)
        rows = doc['hallWalk']['legs'][27]['samples']
        start, end = (233, 55, 766), (233, 49, 758)

        def check():
            hall.leg_samples(rows, start, end, [None, None], brake=.61)

        check()
        extra = rows[-1].copy()
        extra[4] += 1
        extra[9] += 1
        rows.append(extra)
        with self.assertRaisesRegex(ValueError, 'continued after hall turn'):
            check()
        # If one side missed the floor, five new paired samples are needed.
        rows[-6][10] = False
        check()
        self.assertEqual(hall.court_descent(doc['hallWalk'])['stableSamples'], 5)
        with self.assertRaisesRegex(ValueError, 'continued after hall turn'):
            hall.leg_samples(rows, start, end, [None, None], brake=.61, unfinished=True)

    def test_failed_descent_reports_observed_coast_separately_from_controller_error(self):
        doc = partial_walk(27, 47, court_brake=True)
        doc['error'] = 'Left hall route on leg 27 at Z758.09'
        walk = doc['hallWalk']
        last = walk['legs'][27]['samples'][-1]
        last[3], last[8] = 758.125, 758.25
        trace = hall.court_descent(walk)
        self.assertEqual((trace['clientRemaining'], trace['serverRemaining']), (-.375, -.25))
        self.assertEqual((trace['coastSamples'], trace['stableSamples']), (5, 0))
        message = hall.failure_detail(doc)
        self.assertIn('recorded descent', message)
        self.assertIn(doc['error'], message)
        last[3] = float('nan')
        self.assertNotIn('recorded descent', hall.failure_detail(doc))
        self.assertIn(doc['error'], hall.failure_detail(doc))

    def test_unpictured_turn_cannot_delay_input_and_capture_cannot_arm_twice(self):
        for leg in (0, 20):
            doc = partial_walk(leg, 7)
            rows = doc['hallWalk']['legs'][leg]['samples']
            for row in rows[5:]:
                row[0] = False
                row[1:4], row[6:9] = rows[0][1:4], rows[0][6:9]
            with self.assertRaisesRegex(ValueError, 'departure tick|invalid hall view'):
                contact.hall_progress(doc, TEXT, self.proofs)

    def test_matching_invalid_stall_observations_are_rejected(self):
        for change in (lambda s: s['partitions'].pop(),
                       lambda s: s['approaches'][2]['drySupport'].pop(),
                       lambda s: s['approaches'][0].update(clear=False),
                       lambda s: s['stalls'][1].update(block='minecraft:air'),
                       lambda s: s['stalls'][1].update(facing='north'),
                       lambda s: s['stalls'][0].update(firstHit='252, 55, 740'),
                       lambda s: s['stalls'][1].update(height=.75),
                       lambda s: s['stalls'][1].update(face='up'),
                       lambda s: [row.update(height=.75) for row in s['stalls']],
                       lambda s: s['stalls'][1].update(outline=[1, 1, 1]),
                       lambda s: s['stalls'][0].update(depth=float('nan'))):
            doc = with_stalls()
            leg = doc['hallWalk']['legs'][20]
            for k in ('clientSurvey', 'serverSurvey'):
                change(leg[k])
            with self.subTest(change=change), self.assertRaises(ValueError):
                contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)

    def test_capacity_interruption_preserves_verified_prefix_only(self):
        doc = partial_walk(23, 13)
        detail = contact.hall_progress(doc, TEXT, self.proofs, require_stalls=True)
        self.assertFalse(detail['complete'])
        self.assertEqual((detail['settled'], detail['planned'], detail['lastSamples']), (23, 42, 13))
        self.assertEqual(detail['missingViews'], ['ground', 'ascent'])
        self.assertTrue(detail['surveyed'])
        with self.assertRaisesRegex(ValueError, 'hall leg 23'):
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True, require_stalls=True)
        with self.assertRaises(ValueError):
            contact.hall_progress(with_stalls(), TEXT, self.proofs)

    def test_flat_checkpoint_binds_all_available_frames_without_credit_for_return(self):
        doc = partial_walk(23, 13)
        root = Path('archive')
        metadata = {root/(label+'-view.json'): json.dumps(frame).encode()
                    for label, frame in zip(('before', 'after'), doc['views'])}
        images = {root/(label+'-frame.jpg'): frame['status']['frameSha256']
                  for label, frame in zip(('before', 'after'), doc['views'])}
        for name in ('page', 'out', 'back', 'rooms', 'room-out', 'room-back', 'descent', 'middle',
                     'court', 'court-stair', 'restroom', 'stall', 'wash'):
            images[root/('hall-'+name+'.jpg')] = hashlib.sha256(name.encode()).hexdigest()

        def verify():
            return contact.hall_progress(doc, TEXT, self.proofs, root, require_stalls=True)

        with (patch.object(Path, 'exists', return_value=False), patch.object(Path, 'is_file', return_value=True),
              patch.object(Path, 'is_symlink', return_value=False), patch.object(Path, 'stat') as stat,
              patch.object(Path, 'read_bytes', lambda path: metadata[path]),
              patch.object(contact, 'digest', side_effect=images.__getitem__) as digest):
            stat.return_value.st_size = 100
            self.assertEqual(verify()['missingViews'], ['ground', 'ascent'])
            self.assertCountEqual([call.args[0] for call in digest.call_args_list], images)
            images[root/'hall-wash.jpg'] = images[root/'hall-stall.jpg']
            with self.assertRaisesRegex(ValueError, 'archive.*hall-wash'):
                verify()
            metadata[root/'after-view.json'] = metadata[root/'before-view.json']
            with self.assertRaisesRegex(ValueError, 'different discovery frame'):
                verify()

    def test_profiles_need_the_corresponding_stall_view(self):
        before = contact.hall_progress(partial_walk(20, 4), TEXT, self.proofs, require_stalls=True)
        self.assertEqual(before['stalls'], [])
        stop = contact.hall_progress(partial_walk(20, 5), TEXT, self.proofs, require_stalls=True)
        self.assertEqual([r['firstHit'] for r in stop['stalls']], ['252, 55, 739', '256, 55, 739'])
        self.assertEqual(stop['stalls'][1]['outline'], [1, .5, .5])
        self.assertFalse(stop['complete'])

    def test_checkpoint_at_turn_or_capture_does_not_need_future_input(self):
        for index, count in [(14, 0), (14, 2), (20, 5), (20, 6), (20, 7), (21, 5), (22, 18), (33, 7)]:
            doc = partial_walk(index, count)
            with self.subTest(index=index, count=count):
                detail = contact.hall_progress(doc, TEXT, self.proofs, require_stalls=True)
                self.assertEqual(detail['settled'], index)
                self.assertEqual(detail['lastSamples'], count)
                self.assertEqual(detail['surveyed'], index >= 20)

    def test_checkpoint_cannot_skip_a_stop_or_overstate_the_return(self):
        for change in (lambda d: d.update(passed=True),
                       lambda d: d.update(phaseTicks=100),
                       lambda d: d['hallWalk'].update(complete=True),
                       lambda d: d['checks'].append('native-hall-round-trip'),
                       lambda d: d['checks'].append('actual-iris-state-hall-ascent'),
                       lambda d: d['hallWalk']['legs'][19].pop('view'),
                       lambda d: d['hallWalk']['legs'][4]['samples'].pop(),
                       lambda d: d['hallWalk']['legs'][23]['samples'][-1].__setitem__(6, 263.5),
                       lambda d: d['hallWalk']['legs'][23]['samples'][4].__setitem__(0, True)):
            doc = partial_walk(23, 13)
            change(doc)
            with self.subTest(line=change.__code__.co_firstlineno), self.assertRaises(ValueError):
                contact.hall_progress(doc, TEXT, self.proofs, require_stalls=True)

    def test_room_guide_includes_return_to_directory_and_all_42_legs(self):
        doc = hall_walk(True)
        contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True)
        with self.assertRaisesRegex(ValueError, 'wrong hall detour'):
            self.validate(doc)
        with self.assertRaisesRegex(ValueError, 'wrong hall detour'):
            contact.validate(self.doc, TEXT, hall=self.proofs, require_restroom=True)
        # The same directory is deliberately requested twice.
        guide = doc['hallWalk']['guide']
        guide[3]['frameSha256'] = guide[0]['frameSha256']
        contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True)
        guide[3]['frameSha256'] = guide[2]['frameSha256']
        with self.assertRaisesRegex(ValueError, 'invalid hall view'):
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True)

    def test_room_detour_rejects_substitute_links_or_unwalked_interior(self):
        for change in (lambda g, legs: g[2]['interaction'].update(key='escape'),
                       lambda g, legs: g[3]['interaction'].update(label='Showers  249 55 729'),
                       lambda g, legs: g[4].update(command=g[5]['command']),
                       lambda g, legs: g[4]['interaction']['moves'][3].update(hint='Climb west'),
                       lambda g, legs: g[5]['interaction'].update(key='enter'),
                       lambda g, legs: legs[14]['samples'][15].__setitem__(2,49),
                       lambda g, legs: legs[20].pop('clientFixture'),
                       lambda g, legs: legs[19].update(serverFixture=hall.STALL.copy()),
                       lambda g, legs: legs[20]['serverFixture'].update(facing='north'),
                       lambda g, legs: legs[20]['view'].update(target='252, 55, 740'),
                       lambda g, legs: legs[21]['serverCounter'].pop(),
                       lambda g, legs: legs[21]['clientCounter'][1].update(block='minecraft:cauldron'),
                       lambda g, legs: legs[22].update(to='247, 55, 742'),
                       lambda g, legs: legs[28]['samples'].pop(24)):
            doc = hall_walk(True)
            change(doc['hallWalk']['guide'], doc['hallWalk']['legs'])
            with self.subTest(change=change), self.assertRaises(ValueError):
                contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True)

    def test_both_directions_and_matching_dedicated_reports_are_mandatory(self):
        self.validate(self.doc)
        self.compare.assert_called_once_with(*self.proofs, require_halls=True)
        with self.assertRaisesRegex(ValueError, 'supply --hall'):
            contact.validate(self.doc, TEXT)
        with self.assertRaisesRegex(ValueError, 'separate hall walk'):
            contact.validate(self.doc, TEXT, require_rations=True, hall=self.proofs)
        self.proofs[1]['returnSurvey']['97']['turns'] = 1
        with self.assertRaisesRegex(ValueError, 'different dedicated chamber'):
            self.validate(self.doc)

    def test_reject_missing_reversed_or_discontinuous_flights(self):
        for mutate in (lambda legs: legs.pop(), lambda legs: legs.reverse(),
                       lambda legs: legs[12].update(yaw=0), lambda legs: legs[15].update(pitch=35),
                       lambda legs: legs[4].update(to='217, 73, 720'),
                       lambda legs: legs[3]['samples'][8].__setitem__(0,False),
                       lambda legs: legs[6]['samples'][35].__setitem__(2,72),
                       lambda legs: legs[6]['samples'][35].__setitem__(7,68),
                       lambda legs: legs[9]['samples'][0].__setitem__(4,1),
                       lambda legs: legs[21]['samples'][40].__setitem__(9,1),
                       lambda legs: legs[21]['samples'][40].__setitem__(1,209.99),
                       lambda legs: legs[21]['samples'][40].__setitem__(3,float('nan')),
                       lambda legs: legs[23]['samples'][-2].__setitem__(10,False),
                       lambda legs: legs[2]['samples'].pop(30),
                       lambda legs: legs[11]['samples'][7].__setitem__(5,False)):
            report = deepcopy(self.doc)
            mutate(report['hallWalk']['legs'])
            with self.subTest(mutate=mutate), self.assertRaises(ValueError):
                self.validate(report)

    def test_continue_from_the_same_discovery_frame(self):
        after = self.doc['views'][1]
        after['clientTick'] = self.doc['hallWalk']['legs'][0]['samples'][0][4]
        with self.assertRaisesRegex(ValueError, 'hall before release'):
            self.validate(self.doc)
        after.update(clientTick=410, x=215.54)
        with self.assertRaisesRegex(ValueError, 'changed approach'):
            self.validate(self.doc)

    def test_client_motion_alone_cannot_cover_a_server_stall(self):
        rows = self.doc['hallWalk']['legs'][8]['samples']
        for row in rows:
            row[9] = rows[0][9]
        with self.assertRaisesRegex(ValueError, 'hall leg 8 .*stale server'):
            self.validate(self.doc)

    def test_interrupted_room_click_keeps_last_page_and_action(self):
        doc = hall_walk(True)
        doc.update(passed=False, error='unconfirmed suggestion')
        walk = doc['hallWalk']
        walk['legs'].clear()
        del walk['guide'][4:]
        walk['guide'][-1]['interaction'].pop('closed')
        message = 'before departure .*4 guide requests, last page rooms .*clicked link.*unconfirmed suggestion'
        with self.assertRaisesRegex(ValueError, message):
            contact.validate(doc, TEXT, hall=self.proofs, require_restroom=True)

    def test_interrupted_flight_keeps_both_last_positions_and_the_original_error(self):
        self.doc.update(passed=False, error='interrupted on descent')
        legs = self.doc['hallWalk']['legs']
        del legs[3:]
        del legs[2]['samples'][30:]
        with self.assertRaisesRegex(ValueError, 'hall leg 2 .*30 samples, client .*server .*interrupted on descent'):
            self.validate(self.doc)
        legs[2]['samples'].clear()
        with self.assertRaisesRegex(ValueError, 'hall leg 2 .*interrupted on descent'):
            self.validate(self.doc)

    def test_no_missing_or_recycled_review_frames(self):
        for mutate in (lambda w: w.update(actor='different'), lambda w: w.update(complete=False),
                       lambda w: w['legs'][15].pop('view'),
                       lambda w: w['legs'][5]['view'].update(sample=6),
                       lambda w: w['legs'][2]['view'].update(clientTick=600),
                       lambda w: w['legs'][12]['view'].update(yaw=0),
                       lambda w: w['legs'][15]['view'].update(pitch=35),
                       lambda w: w['legs'][12]['view'].update(irisActive=True),
                       lambda w: w['legs'][2]['view'].update(frameSha256=w['legs'][5]['view']['frameSha256'])):
            report = deepcopy(self.doc)
            mutate(report['hallWalk'])
            with self.subTest(mutate=mutate), self.assertRaises(ValueError):
                self.validate(report)
        self.doc['checks'].remove('native-hall-round-trip')
        with self.assertRaisesRegex(ValueError, 'hall control order'):
            self.validate(self.doc)

    def test_only_the_native_suggestions_and_matching_personal_chat(self):
        for change in (lambda g: g.pop(), lambda g: g.reverse(), lambda g: g[0].update(sent=344),
                       lambda g: g[1].update(clientTick=422), lambda g: g[2].update(added=364),
                       lambda g: g[0].update(yaw=89), lambda g: g[2].update(z=726.7),
                       lambda g: g[0]['links'].update({'Entry to hall': '/prison cancel'}),
                       lambda g: g[0]['links'].pop('Restroom  249 55 742'),
                       lambda g: g[1].update(command=g[2]['command']),
                       lambda g: g[2].update(text=g[1]['text']),
                       lambda g: g[2].update(frameSha256=g[0]['frameSha256']),
                       lambda g: g[1].update(body=g[2]['body'], text=g[2]['text'])):
            report = deepcopy(self.doc)
            change(report['hallWalk']['guide'])
            with self.subTest(change=change), self.assertRaises(ValueError):
                self.validate(report)
        self.proofs[1]['doorWalks']['hall-97']['out'] += ' changed'
        with self.assertRaisesRegex(ValueError, 'dedicated directions differ'):
            self.validate(self.doc)

    def test_another_valid_housing_roll_is_still_a_different_page(self):
        page = self.proofs[1]['doorWalks']['hall-97']
        page['page'] = page['page'].replace('Dormitory', 'Stacked gallery')
        with self.assertRaisesRegex(ValueError, 'dedicated directions differ'):
            self.validate(self.doc)

    def test_closed_chat_must_show_the_entire_reply(self):
        for i in range(3):
            for change in (lambda p: p.update(visibleLines=9), lambda p: p.update(scroll=1),
                           lambda p: p.pop('lineWidths'), lambda p: p['lineWidths'].pop(),
                           lambda p: p['lineWidths'].__setitem__(-1, 321)):
                report = deepcopy(self.doc)
                change(report['hallWalk']['guide'][i])
                with self.subTest(page=i, change=change), self.assertRaisesRegex(ValueError, 'clipped'):
                    self.validate(report)

    def test_native_suggestions_must_be_clicked_confirmed_and_cancelled_in_order(self):
        for i, change in ((0, lambda a: a.update(key='escape')), (0, lambda a: a.update(draft=hall.PAGE)),
                          (1, lambda a: a.update(closed=a['closed']-1)),
                          (1, lambda a: a.update(clicked=a['opened'])),
                          (2, lambda a: a.update(key='enter')), (2, lambda a: a.update(x=300)),
                          (2, lambda a: a.update(y=float('nan'))),
                          (2, lambda a: a['moves'].pop()),
                          (1, lambda a: a['moves'][2].update(hint=a['moves'][3]['hint'])),
                          (1, lambda a: a['moves'][1].update(x=a['moves'][0]['x'])),
                          (2, lambda a: a['moves'][5].update(row=6))):
            report = deepcopy(self.doc)
            change(report['hallWalk']['guide'][i]['interaction'])
            with self.subTest(page=i, change=change), self.assertRaises(ValueError):
                self.validate(report)

    def test_room_positions_and_visible_reply_age(self):
        pages = self.doc['hallWalk']['guide']
        for old, new in [('233 49', '233 55'), ('249 55 729', '249 55 730'),
                         ('Dormitory', 'Showers'), ('south', 'north'), ('Middle', 'Upper')]:
            report = deepcopy(self.doc)
            page = report['hallWalk']['guide'][0]
            page['body'] = page['body'].replace(old, new)
            page['text'] = TEXT[hall.RESULT] % page['body']
            with self.subTest(change=new), self.assertRaises(ValueError):
                self.validate(report)
        for page in pages:
            for key in ('sent', 'added', 'captured', 'clientTick'):
                page[key] += 2
            for key in ('opened', 'clicked', 'closed'):
                page['interaction'][key] += 2
        with self.assertRaisesRegex(ValueError, 'before guide faded'):
            self.validate(self.doc)

    def test_every_stop_has_its_own_capture_path(self):
        self.check_paths(self.doc, {'page', 'out', 'back', 'descent', 'middle', 'ground', 'ascent'}, 2, False)

    def test_room_frames_are_read_from_the_extended_walk(self):
        self.check_paths(hall_walk(True), {
            'page', 'out', 'back', 'rooms', 'room-out', 'room-back', 'descent', 'middle', 'court',
            'court-stair', 'restroom', 'stall', 'wash', 'ground', 'ascent'
        }, 21, True)

    def check_paths(self, doc, expected, changed, restroom):
        seen = set()

        def image(p):
            self.assertEqual(p.parent.parent,Path('captures/writer'))
            self.assertEqual(p.name,'frame.jpg')
            seen.add(p.parent.name)
            return hashlib.sha256(p.parent.name.removeprefix('hall-').encode()).hexdigest()

        with (patch.object(Path,'is_file',return_value=True), patch.object(Path,'is_symlink',return_value=False),
              patch.object(Path,'stat') as stat, patch.object(hall,'digest',image)):
            stat.return_value.st_size = 100
            hall.verify(doc, self.proofs, Path('captures'), TEXT, restroom)
            self.assertEqual(seen, {'hall-'+s for s in expected})
            doc['hallWalk']['legs'][changed]['view']['frameSha256'] = 'a'*64
            with self.assertRaisesRegex(ValueError, 'hall capture mismatch'):
                hall.verify(doc, self.proofs, Path('captures'), TEXT, restroom)
