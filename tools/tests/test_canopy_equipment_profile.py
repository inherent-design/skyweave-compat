from copy import deepcopy
from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from canopy_session_probe import validate_equipment_profile


class CanopyEquipmentProfileTest(unittest.TestCase):
    def reference(self):
        return {
            'reform': {'version': '0.4.0', 'sha256': '179dbbc9caf062a13435d71f128626ccc65340bf60000e93490a6eedea449d4e'},
            'parachutist': {'version': '1.1.0', 'sha256': '3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb'},
            'curios': {'version': '9.6.0+1.21.1', 'sha256': 'legacy-reference'},
            'travelersbackpack': {'version': '10.1.41', 'sha256': 'c0fabf0ff28654f23a5a11697f2222377b5df2eb870deddd646e1f911ce0ffd1'},
        }

    def current(self):
        mods = self.reference()
        mods['curios'] = {'version': '9.6.1+1.21.1', 'sha256': '84188457b9ef22e74113f1856fca7ffeb1195445627bfdf976f2e3006f0f3f5b'}
        mods['travelersbackpack'] = {'version': '10.1.42', 'sha256': '33aaf272a8227b42d32d7ff8cceaf96cef1ea74381507f3ff484a8276d66c299'}
        return mods

    def test_reference_and_current_remain_distinct(self):
        reference, current = self.reference(), self.current()
        validate_equipment_profile(reference, 'reference')
        validate_equipment_profile(current, 'current')
        for mods, profile in [(reference, 'current'), (current, 'reference')]:
            with self.subTest(profile=profile), self.assertRaisesRegex(ValueError, 'Unsupported minimum artifact'):
                validate_equipment_profile(mods, profile)
        for key in ['curios', 'travelersbackpack']:
            mixed = deepcopy(current); mixed[key] = reference[key]
            with self.subTest(mixed=key), self.assertRaisesRegex(ValueError, 'Unsupported minimum artifact'):
                validate_equipment_profile(mixed, 'current')

    def test_current_refuses_changed_archives_and_metadata_only_successors(self):
        for key in self.current():
            changed = self.current(); changed[key]['sha256'] = '0' * 64
            with self.subTest(changed=key), self.assertRaisesRegex(ValueError, 'Minimum original archive differs'):
                validate_equipment_profile(changed, 'current')

        for key in ['curios', 'travelersbackpack', 'parachutist', 'reform']:
            changed = self.current(); changed[key]['version'] = '999.0.0'
            with self.subTest(version=key), self.assertRaisesRegex(ValueError, 'Unsupported minimum artifact'):
                validate_equipment_profile(changed, 'current')

    def test_public_provider_is_explicit_and_does_not_relabel_historical_cohorts(self):
        public = self.current()
        public['reform'] = {'version': '0.7.0', 'sha256': 'bec0b1d79e68e00b10646ad03d94bfcc46f7aa5703a48cc7a775b686201491c1'}
        validate_equipment_profile(public, 'public-070')
        for mods, profile in [(public, 'current'), (self.current(), 'public-070'), (self.reference(), 'public-070')]:
            with self.subTest(profile=profile), self.assertRaisesRegex(ValueError, 'Unsupported minimum artifact'):
                validate_equipment_profile(mods, profile)
        for key in public:
            changed = deepcopy(public)
            changed[key]['sha256'] = '0' * 64
            with self.subTest(changed=key), self.assertRaisesRegex(ValueError, 'Minimum original archive differs'):
                validate_equipment_profile(changed, 'public-070')


if __name__ == '__main__':
    unittest.main()
