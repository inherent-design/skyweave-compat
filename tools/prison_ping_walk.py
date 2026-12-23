# SPDX-License-Identifier: Apache-2.0
"""Correlate the aiming frame and one local Ping Wheel input with send and receipt."""

import math
import re

from prison_fixture import digest
from prison_gallery import require


SCENES = ('before', 'active', 'expired')
PAN = ('before', 'opposite-before', 'active', 'opposite-active', 'expired')
LOCATION = 'ping-wheel-c2s:ping-location'
PING_NAMESPACES = ('ping-wheel-c2s:', 'ping-wheel-s2c:', 'pingwheel:')
SETTINGS = dict(pingDuration=10, pingDistance=2048, raycastDistance=1024,
                defaultChannelMode='AUTO', playerTrackingEnabled=True, msToRegenerate=1000, rateLimit=5)


def number(value, low, high):
    require(type(value) is int and low <= value <= high, 'invalid ping clock')
    return value


def delivery(trace, end_ms):
    packets = trace['packets']
    require(isinstance(packets, list) and 0 < len(packets) <= 32 and trace['overflow'] is False,
            'incomplete ping observations')
    press, release = trace['pressed'], trace['released']
    tick, ms = trace['start'], 0
    upstream = []
    dispatched = False
    for row in packets:
        tick = number(row['at'], tick, trace['finished'])
        ms = number(row['ms'], ms, end_ms)
        require(len(row['id']) <= 256 and row['id'].startswith(PING_NAMESPACES)
                and re.fullmatch('[a-z0-9_.-]+:[a-z0-9_./-]+', row['id'])
                and row['endpoint'] in ('client', 'send', 'server'), 'wrong ping packet')
        if row['afterPress'] is True:
            dispatched = True
            require(tick >= press and ms >= trace['pressMs'], 'packet predates input')
        else:
            require(row['afterPress'] is False and not dispatched and tick <= press and ms <= trace['pressMs'],
                    'packet out of order')
        if row['endpoint'] != 'client':
            require(row['id'] == LOCATION and dispatched and tick <= release + 20, 'unrelated Ping Wheel traffic')
            upstream.append(row)
        else:
            require(not row['id'].startswith('ping-wheel-c2s:'), 'serverbound payload on client endpoint')
    require([r['endpoint'] for r in upstream] == ['send', 'server']
            and upstream[0]['id'] == upstream[1]['id'], 'expected a matching Ping Wheel send and receipt')
    for side in ('sending', 'receiving'):
        traffic = trace[side]
        require(all(type(traffic[k]) is int and 0 < traffic[k] <= 2**31-1 for k in ('before', 'input', 'after')),
                'missing movement control on ' + side)
        types = traffic['types']
        require(isinstance(types, dict) and 0 < len(types) <= 32
                and all(len(k) <= 256 and re.fullmatch('[a-z0-9_.-]+:[a-z0-9_./-]+', k)
                        and type(v) is int and 0 < v <= 2**31-1 for k, v in types.items())
                and {k: v for k, v in types.items() if k.startswith(PING_NAMESPACES)} == {LOCATION: 1},
                'inconsistent input payload counts on ' + side)
    require(trace['delivery'] == 'matched', 'probe refused ping delivery')
    return upstream[1]


def verify_aim(aim):
    require(aim['name'] == 'aim' and aim['block'] == 'minecraft:smooth_quartz' and aim['face'] == 'NORTH',
            'wrong crosshair target')
    require(all(type(aim[k]) in (float, int) and math.isfinite(aim[k])
                for k in ('x', 'feetY', 'z', 'eyeY', 'yaw', 'pitch', 'hitX', 'hitY', 'hitZ')),
            'invalid aim coordinates')
    # The north face is half a block closer than the centre of the pier.
    dx, dy, dz = 215.5-aim['x'], 97.5-aim['eyeY'], 729-aim['z']
    require(abs(aim['eyeY']-aim['feetY']-1.62) < .01
            and math.dist((aim['hitX'], aim['hitY'], aim['hitZ']), (215.5, 97.5, 729)) < .01
            and abs(aim['yaw'] - math.degrees(math.atan2(-dx, dz))) < .1
            and abs(aim['pitch'] - math.degrees(math.atan2(-dy, math.hypot(dx, dz)))) < .1,
            'camera missed the north face')


def projected_hit(aim, frame):
    """Offset from the crosshair in units of 1/600 frame height."""
    yaw, pitch = math.radians(frame['yaw']), math.radians(frame['pitch'])
    dx = aim['hitX'] - frame['x']
    dy = aim['hitY'] - aim['eyeY']
    dz = aim['hitZ'] - frame['z']
    forward = dz*math.cos(yaw) - dx*math.sin(yaw)
    depth = forward*math.cos(pitch) - dy*math.sin(pitch)
    require(depth > 0, 'pier behind camera')
    scale = 300 / (math.tan(math.radians(frame['fov']/2)) * depth)
    return (-scale * (dx*math.cos(yaw) + dz*math.sin(yaw)),
            -scale * (dy*math.cos(pitch) + forward*math.sin(pitch)))


def marker_motion(trace):
    """Compare each lit view to its own unmarked background. Never use a file hash as a pixel test."""
    fov = trace['aim']['fov']
    require((trace.get('markerSampling'), fov) in {('pier-v1', 70), ('pier-fov-v2', 70), ('pier-fov-v2', 90)}
            and all(frame['fov'] == fov for frame in trace['frames']), 'wrong pier sampling projection')
    dx, dy = (58, 19) if fov == 90 else (83, 27)
    before, opposite, active, turned, expired = trace['frames']
    size = None
    fields = {}
    for row in trace['frames']:
        samples = row['samples']
        width, height = samples['width'], samples['height']
        require(type(width) is type(height) is int and 600 <= height <= width <= 4096
                and size in (None, (width, height)), 'changed ping framebuffer')
        size = width, height
        for side in ('left', 'right'):
            raw = samples[side]
            require(isinstance(raw, str) and re.fullmatch('[0-9a-f]{1250}', raw), 'invalid marker patch')
            fields[row['name'], side] = bytes.fromhex(raw)

    def change(old, new, side):
        dark, lit = (fields[row['name'], side] for row in (old, new))
        return [b-a for a, b in zip(dark, lit, strict=True)]

    def quiet(old, new, side):
        # Allow individual sparkling pixels, never a second marker or a wholesale scene change.
        delta = change(old, new, side)
        require(sum(abs(v) >= 40 for v in delta) <= 3 and sum(map(abs, delta)) <= 625*8,
                'unexpected change in ' + new['name'] + ' ' + side + ' control')

    result = []
    for old, new, side, mirror, offset in ((before, active, 'left', 'right', -dx),
                                           (opposite, turned, 'right', 'left', dx)):
        quiet(old, new, mirror)
        x, y = projected_hit(trace['aim'], new)
        # The shipped marker has a compact light center on the unlit quartz.
        pixels = [(offset+i%25-12, dy+i//25-12) for i, v in enumerate(change(old, new, side)) if v >= 40]
        require(5 <= len(pixels) <= 160, 'missing or diffuse marker in ' + new['name'])
        cx = sum(a for a, _ in pixels) / len(pixels)
        cy = sum(b for _, b in pixels) / len(pixels)
        require(math.hypot(cx-x, cy-y) <= 3 and sum(math.hypot(a-x, b-y) <= 9 for a, b in pixels)
                >= .9*len(pixels), 'marker missed the projected quartz face in ' + new['name'])
        result.append(dict(view=new['name'], bright=len(pixels), offset=[round(cx, 2), round(cy, 2)],
                           projected=[round(x, 2), round(y, 2)]))
    for side in ('left', 'right'):
        quiet(before, expired, side)
    return result


def review_frames(report, captures):
    trace = report['pingWalk']
    status = report['views'][1]['status']
    require(all(trace[k] == status[k] for k in ('actor', 'world', 'provider'))
            and trace['target'] == '215, 97, 729' and trace['face'] == 'NORTH', 'changed ping station')
    require(trace['mapping'] == 'key.pingwheel.ping_location' and trace['key'] == 'key.keyboard.g'
            and trace['modifier'] == 'NONE' and trace['conflicts'] == [], 'wrong effective ping binding')
    require(trace['version'] == '1.12.2' and trace['settings'] == SETTINGS
            and all(type(trace['settings'][k]) is type(v) for k, v in SETTINGS.items()),
            'changed Ping Wheel provider or settings')
    frames = trace['frames']
    pan = 'markerSampling' in trace or any('samples' in row for row in frames)
    require([row['name'] for row in frames] == list(PAN if pan else SCENES), 'missing ping frames')
    before, active, expired = frames[0], frames[2 if pan else 1], frames[-1]
    aim = trace['aim']
    verify_aim(aim)
    start = number(trace['start'], 1, 4799)
    finished = number(trace['finished'], start+1, min(start+599, number(report['ticks'], 1, 4799)))
    press = number(trace['pressed'], start+221, finished)
    release = number(trace['released'], press+1, press+1)
    press_ms = number(trace['pressMs'], 0, 2**63-1)
    release_ms = number(trace['releaseMs'], press_ms, 2**63-1)
    number(before['at'], start+214, press-7)
    number(before['ms'], 0, press_ms)
    number(aim['at'], press-1, press-1)
    number(aim['ms'], before['ms'], press_ms)
    number(active['at'], release+15, finished)
    number(active['ms'], release_ms, press_ms+9999)
    number(expired['at'], max(release+225, active['at']+15), finished-1)
    number(expired['ms'], release_ms+11000, 2**63-1)
    end_ms = number(trace['finishMs'], expired['ms'], 2**63-1)
    last = report['contactSteps'][-1]
    client, server = last['client'][3], last['server'][3]
    offset = finished - number(trace['clientTick'], 1, 2**31-1)
    if pan:
        opposite, turned = frames[1], frames[3]
        number(opposite['at'], before['at']+15, press-7)
        number(opposite['ms'], before['ms'], aim['ms'])
        number(turned['at'], active['at']+15, expired['at']-15)
        number(turned['ms'], active['ms'], press_ms+9999)
        ordered = (before, opposite, aim, active, turned, expired)
    else:
        ordered = (before, aim, active, expired)
    for frame in ordered:
        yaw = -12 if frame['name'].startswith('opposite-') else 12
        client = number(frame['clientTick'], client+1, trace['clientTick']-1)
        server = number(frame['serverTick'], server, number(trace['serverTick'], 1, 2**31-1))
        require(frame['at'] - client == offset, 'interrupted ping camera')
        require(frame['irisActive'] is frame['irisEnabled'] is False and frame['irisError'] == 'Optional.empty'
                and frame['fov'] == report['views'][0]['fov'] and frame['guiScale'] == 5
                and (frame is aim or abs(frame['yaw']-yaw) < .1 and abs(frame['pitch']-21) < .1)
                and all(abs(frame[k]-report['views'][1][k]) < .01 for k in ('x', 'z', 'feetY')),
                'changed ping view')
        sha = frame['frameSha256']
        require(re.fullmatch('[a-f0-9]{64}', sha)
                and all(sha != view['status']['frameSha256'] for view in report['views']), 'invalid ping frame')
        if captures is not None:
            image = captures / 'writer' / ('ping-' + frame['name']) / 'frame.jpg'
            require(not image.is_symlink() and image.is_file() and 0 < image.stat().st_size <= 512*1024
                    and digest(image) == sha, 'ping capture mismatch')
    # A still camera can return to the same image after expiry.
    require(active['frameSha256'] not in (before['frameSha256'], expired['frameSha256']),
            'no distinct active ping frame')
    require(all(aim['frameSha256'] != frame['frameSha256'] for frame in frames), 'reused crosshair frame')
    if pan:
        # The original view can match exactly after expiry.
        require(len({frame['frameSha256'] for frame in ordered[:-1]}) == 5
                and expired['frameSha256'] not in {opposite['frameSha256'], turned['frameSha256']},
                'reused opposite ping frame')
    return active, end_ms


def failure_detail(report, captures):
    """Preserve an independent frame diagnosis even if the trial never delivered a packet."""
    trace = report['pingWalk']
    stopped = 'native-world-and-integrated-server-retired' in report.get('checks', [])
    reason = trace.get('delivery')
    if reason in (None, 'matched'):
        reason = report.get('error', 'incomplete')
    images = 'incomplete'
    if 'aim' in trace and 'finished' in trace:
        try:
            review_frames(report, captures)
            pan = 'markerSampling' in trace
            images = 'metadata only' if captures is None else 'six hashes matched' if pan else 'four hashes matched'
            if pan:
                try:
                    marker_motion(trace)
                    images += ', both marker offsets and expiry agree'
                except (KeyError, ValueError, TypeError, IndexError, AttributeError, OverflowError) as error:
                    images += ', marker rejected ' + str(error)[:120]
        except (KeyError, ValueError, TypeError, IndexError, AttributeError, OSError, OverflowError) as error:
            images = 'rejected ' + str(error)[:120]
    # Older probes counted the wire identifier but filtered timed rows by mod ID.
    # Keep both observations, including an independent shutdown failure.
    detail = f'failed ping trial (probe reported {str(reason)[:180]}, retirement observed={stopped}, frames={images})'
    counted = False
    for side in ('sending', 'receiving'):
        counts = trace.get(side, {}).get('types', {})
        if LOCATION in counts:
            counted = True
            detail += f' {side} {LOCATION}={str(counts[LOCATION])[:12]}'
    if trace.get('packets') == []:
        detail += ' no timed packets'
        if counted:
            detail += ' (location counters present, timing incomplete)'
    if report.get('error') and str(reason) not in report['error']:
        detail += ' writer error ' + str(report['error'])[:200]
    return detail


def verify(report, captures, *, require_marker=False):
    trace = report['pingWalk']
    pan = 'markerSampling' in trace
    require(not require_marker or pan, 'missing pier samples')
    scenes = ('before', 'opposite-before', 'aim', 'active', 'opposite-active', 'expired') if pan else ('before', 'aim', 'active', 'expired')
    checks = ['completed-native-frame-after-discovery',
              *('actual-iris-state-ping-' + s for s in scenes),
              'client-ceiling-cache-retired', 'native-world-and-integrated-server-retired',
              'native-contact-views', 'native-ping-received']
    require([k for k in report['checks'] if k in checks] == checks, 'wrong ping check order')
    require(not any(k.startswith('actual-iris-state-ping-') and k not in checks for k in report['checks']),
            'mixed ping capture modes')
    active, end_ms = review_frames(report, captures)
    if pan:
        marker_motion(trace)
    arrival = delivery(trace, end_ms)
    require(arrival['at'] <= active['at'] and arrival['ms'] <= active['ms'], 'active view predates packet receipt')
    return arrival['id']
