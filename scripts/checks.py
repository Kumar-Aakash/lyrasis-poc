"""Small scenario-check recorder shared by the verify scripts. Writes results to
docs/scorecard.json so the console and the README can show what was measured."""
import datetime, json, os, platform, time, traceback

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCORECARD = os.path.join(ROOT, 'docs', 'scorecard.json')

class Checks:
    def __init__(self, package, spec):
        self.package, self.spec, self.results = package, spec, []

    def run(self, scenario, title, fn):
        t0 = time.time()
        try:
            detail = fn() or ''
            ok = True
        except AssertionError as e:
            ok, detail = False, str(e) or 'assertion failed'
        except Exception as e:  # report and keep going
            ok, detail = False, f'{e.__class__.__name__}: {e}'
            traceback.print_exc()
        ms = int((time.time() - t0) * 1000)
        self.results.append({'scenario': scenario, 'title': title, 'status': 'pass' if ok else 'fail',
                             'detail': str(detail)[:300], 'ms': ms})
        print(f"{'PASS' if ok else 'FAIL'}  {scenario}  {title}  ({ms} ms){'' if ok else '  -> ' + str(detail)}")
        return ok

    def save(self):
        data = {'generated': None, 'packages': []}
        if os.path.exists(SCORECARD):
            try:
                data = json.load(open(SCORECARD))
            except ValueError:
                pass
        data['packages'] = [p for p in data.get('packages', []) if p.get('package') != self.package]
        data['packages'].append({
            'package': self.package, 'spec': self.spec, 'kind': 'live',
            'ran_at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ'),
            'machine': f'{platform.system()} {platform.machine()}', 'results': self.results})
        data['generated'] = data['packages'][-1]['ran_at']
        json.dump(data, open(SCORECARD, 'w'), indent=2)
        failed = [r for r in self.results if r['status'] != 'pass']
        print(f"\n{len(self.results) - len(failed)}/{len(self.results)} live checks passed for {self.package}.")
        return 1 if failed else 0
