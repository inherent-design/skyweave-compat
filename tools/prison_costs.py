# SPDX-License-Identifier: Apache-2.0
"""Summarize native Prison spatial costs from a stopped writer and cold reader."""

import argparse
from collections import defaultdict
import json
from pathlib import Path

PHASES = ('plan', 'emit', 'light', 'requestNoise', 'requestFull')


def require(condition, detail):
    if not condition:
        raise ValueError('Spatial costs: ' + detail)


def natural(value):
    return type(value) is int and value >= 0


def position(row):
    x, z = row['x'], row['z']
    require(type(x) is int and type(z) is int, 'invalid coordinate')
    return x, z


def distribution(rows):
    """Nearest ranks. Union time counts overlapping work in this phase only once."""
    if not rows:
        return {'count': 0}
    durations = sorted(row['durationNs'] for row in rows)
    slowest = max(rows, key=lambda row: row['durationNs'])
    end = union = 0
    for row in rows:
        start = row['startNs']
        stop = start + row['durationNs']
        union += max(0, stop - max(start, end))
        end = max(end, stop)
    return dict(count=len(rows), medianNs=durations[(len(rows) - 1) // 2],
                p95Ns=durations[(95 * len(rows) - 1) // 100], maxNs=durations[-1],
                slowest=position(slowest), unionNs=union, over50ms=sum(t > 50_000_000 for t in durations))


def summarize(proof, reading):
    """Validate measurements against independent native chunk check names."""
    costs = proof['costs']
    rows, bodies, window = costs['samples'], costs['bodies'], costs['windowNs']
    count = proof['chunkCount']
    require(type(count) is int and 8 <= count <= 160 and isinstance(bodies, list) and len(bodies) == count,
            'incomplete body observations')
    require(costs['overflow'] is False and isinstance(rows, list) and 0 < len(rows) <= 4096
            and natural(window) and window > 0, 'incomplete observation window')
    selected = [position(body) for body in bodies]
    require(selected == sorted(set(selected)), 'duplicate or unordered selected chunk')
    prefix = 'actual-cold-body-' if reading else 'original-noise-stage-'
    names = [name for name in proof['checks'] if name.startswith(prefix)]
    require(len(names) == count and set(names) == {f'{prefix}[{x}, {z}]' for x, z in selected},
            'selection differs from native checks')
    for body in bodies:
        require(body['lightCorrect'] is True, 'selected chunk without final lighting')
        require(natural(body['nonAir']) and natural(body['entityStates'])
                and 256 + body['entityStates'] <= body['nonAir'] <= 65536, 'invalid voxel counts')

    by_phase = defaultdict(list)
    last_start = last_request_end = 0
    requests = []
    for row in rows:
        phase, start = row['phase'], row['startNs']
        require(phase in PHASES and natural(start) and last_start <= start <= window, 'phase or clock')
        require(row.get('failed') is False and natural(row.get('durationNs'))
                and start + row['durationNs'] <= window, 'failed, pending or out-of-window task')
        last_start = start
        coords = position(row)
        by_phase[phase].append(row)
        if phase.startswith('request'):
            require(start >= last_request_end, 'overlapping server requests')
            last_request_end = start + row['durationNs']
            requests.append((phase, coords))
    passes = ['requestFull'] if reading else ['requestNoise', 'requestFull']
    require(requests == [(phase, point) for phase in passes for point in selected],
            'request order or coverage differs')
    observed = set(selected)
    emitted = {position(row) for row in by_phase['emit']}
    lights = {position(row) for row in by_phase['light']}
    require(by_phase['plan'], 'no measured court planning')
    require(natural(proof['nativeNoiseChunks']) and len(emitted) == proof['nativeNoiseChunks'],
            'emission count differs from independent noise hook')
    if reading:
        require(not emitted, 'cold regeneration')
    else:
        require(observed <= emitted, 'missing selected emission')
        require(observed <= lights, 'missing selected light task')
    return dict(windowNs=window, phases={phase: distribution(by_phase[phase]) for phase in PHASES},
                selected={phase: distribution([r for r in by_phase[phase] if position(r) in observed])
                          for phase in ('emit', 'light')},
                chunks=count, nonAir=sum(row['nonAir'] for row in bodies),
                entityStates=sum(row['entityStates'] for row in bodies),
                maxEntityStates=max(row['entityStates'] for row in bodies),
                repeatedEmissions=len(by_phase['emit']) - len(emitted))


def compare(writer, reader):
    from prison_courts import observations
    require(type(writer['seed']) is int and natural(writer['writerPid']) and natural(reader['writerPid'])
            and writer['writerPid'] != reader['writerPid'] and type(reader['sourceWriterPid']) is int
            and reader['sourceWriterPid'] == writer['writerPid'], 'writer and cold reader identity')
    for proof in (writer, reader):
        require(proof['passed'] is True and proof['actualServerStopped'] is True,
                'need successful stopped processes')
    version = writer.get('constructionVersion')
    require(version in (7, 8), 'expected paired routes')
    require(observations(writer, writer['seed'], False, version, True)
            == observations(reader, writer['seed'], True, version, True), 'body counts or court witness changed')
    return dict(profile=writer['profile'], writer=summarize(writer, False), reader=summarize(reader, True))


def read(path):
    require(not path.is_symlink() and path.is_file() and path.stat().st_size <= 4 * 1024 ** 2,
            'expected a bounded native proof file')
    return json.loads(path.read_bytes())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('writer', type=Path)
    parser.add_argument('reader', type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(compare(read(args.writer), read(args.reader)), indent=2))
    except (OSError, KeyError, TypeError, ValueError, IndexError, AttributeError) as error:
        parser.error(f'cost evidence rejected ({error})')


if __name__ == '__main__':
    main()
