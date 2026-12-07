import collections
import json
import os
import re
import subprocess
import sys

out, tag = sys.argv[1], sys.argv[2]
jfr_tool = os.path.expanduser('~/jdk/bin/jfr')
jfr_file = os.path.join(out, tag + '.jfr')
summary = {'tag': tag}


def events(names):
    raw = subprocess.run([jfr_tool, 'print', '--json', '--events', names, jfr_file], capture_output=True, text=True).stdout
    try:
        return json.loads(raw)['recording']['events']
    except (ValueError, KeyError):
        return []


def nanos(value):
    if isinstance(value, (int, float)):
        return value
    match = re.match(r'PT([\d.]+)S', str(value))
    return float(match.group(1)) * 1e9 if match else 0.0


if os.path.exists(jfr_file):
    gcs = events('jdk.GarbageCollection')
    pauses = [nanos(event['values'].get('sumOfPauses', 0)) / 1e6 for event in gcs]
    summary['gc'] = {
        'count': len(gcs),
        'totalPauseMs': round(sum(pauses), 1),
        'maxPauseMs': round(max(pauses), 1) if pauses else 0,
        'byName': dict(collections.Counter(event['values'].get('name') for event in gcs))
    }
    heap = [event['values'].get('heapUsed', 0) for event in events('jdk.GCHeapSummary') if event['values'].get('when') == 'After GC']
    summary['heapAfterGcMiB'] = {'max': round(max(heap) / 2**20) if heap else None, 'last': round(heap[-1] / 2**20) if heap else None}
    cpu = events('jdk.CPULoad')
    if cpu:
        summary['cpu'] = {
            'jvmUserMean': round(100 * sum(e['values']['jvmUser'] for e in cpu) / len(cpu), 1),
            'machineMean': round(100 * sum(e['values']['machineTotal'] for e in cpu) / len(cpu), 1),
            'machineMax': round(100 * max(e['values']['machineTotal'] for e in cpu), 1)
        }
    samples = events('jdk.ExecutionSample')
    self_counter, inclusive_counter, total = collections.Counter(), collections.Counter(), 0
    for event in samples:
        thread = (event['values'].get('sampledThread') or {}).get('javaName') or ''
        if 'Region Scheduler' not in thread:
            continue
        frames = [f['method']['type']['name'].split('.')[-1] + '.' + f['method']['name'] for f in (event['values'].get('stackTrace') or {}).get('frames', [])]
        if not frames:
            continue
        total += 1
        self_counter[frames[0]] += 1
        for frame in set(frames):
            inclusive_counter[frame] += 1
    noise = ('Thread.run', 'TickThreadRunner.run', 'runTick', 'tickServer', 'tickRegion', 'runWith')
    summary['regionSamples'] = total
    if total:
        summary['hotSelf'] = [[name, round(100 * count / total, 1)] for name, count in self_counter.most_common(10)]
        summary['hotInclusive'] = [[name, round(100 * count / total, 1)] for name, count in inclusive_counter.most_common(40) if not name.endswith(noise)][:20]
stats_file = os.path.join(out, tag + '.stats')
if os.path.exists(stats_file):
    cpu, mem = [], []
    for line in open(stats_file):
        parts = line.split()
        if len(parts) >= 3:
            cpu.append(float(parts[1].rstrip('%')))
            value = parts[2]
            scale = {'GiB': 1024, 'MiB': 1, 'KiB': 1 / 1024}
            unit = next((u for u in scale if value.endswith(u)), None)
            if unit:
                mem.append(float(value[:-len(unit)]) * scale[unit])
    if cpu:
        summary['container'] = {'cpuPercentMean': round(sum(cpu) / len(cpu)), 'cpuPercentMax': round(max(cpu)), 'rssMiBMax': round(max(mem)) if mem else None}
watchdog_file = os.path.join(out, tag + '.watchdog')
if os.path.exists(watchdog_file):
    summary['watchdogReports'] = int(open(watchdog_file).read().strip() or 0)
print(json.dumps(summary))
