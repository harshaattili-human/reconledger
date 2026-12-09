"""Checks for the walkthrough's claim that source evidence survives review."""
from copy import deepcopy
import json
from pathlib import Path
import unittest

from demo import verify_sources


class DemoEvidenceTest(unittest.TestCase):
    def test_accepts_reordering_but_rejects_swapped_rows_with_unchanged_counts(self):
        payload = json.loads((Path(__file__).resolve().parents[1] / 'examples/mixed-batch.json').read_text())
        groups = {}
        for side in ('leftRecords', 'rightRecords'):
            for record in reversed(payload[side]):
                ref = record['reference']
                group = groups.setdefault(ref, {'reference': ref, 'leftRecords': [], 'rightRecords': []})
                group[side].append(record.copy())
        batch = {'results': list(groups.values())}
        verify_sources(payload, batch)

        for field in ('recordId', 'amount'):
            changed = deepcopy(groups)
            a, b = changed['INV-100']['leftRecords'][0], changed['INV-101']['leftRecords'][0]
            a[field], b[field] = b[field], a[field]
            with self.subTest(field=field), self.assertRaises(AssertionError):
                verify_sources(payload, {'results': list(changed.values())})
        groups['INV-104']['leftRecords'][0]['reference'] = 'INV-100'
        with self.assertRaisesRegex(AssertionError, 'wrong leftRecords result'):
            verify_sources(payload, batch)


if __name__ == '__main__':
    unittest.main()
