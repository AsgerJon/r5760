"""
TestVersionStamp tests 'version_stamp.py'.
"""
#  Apache-2.0 license
#  Copyright (c) 2026 Asger Jon Vistisen
from __future__ import annotations

import os
from unittest import mock

from . import ReleaseToolingTest


class TestVersionStamp(ReleaseToolingTest):
  """
  The publish job stamps the version it is about to build into
  'gradle.properties' and the heading of 'README.md'. Every other line
  must stay as it was, and a file without the line to replace is an
  error, since the jar would then be built under the old version.
  """

  def setUp(self) -> None:
    super().setUp()
    self.propertiesPath = os.path.join(self.root, 'gradle.properties')
    self.readmePath = os.path.join(self.root, 'README.md')
    self.writeText(self.propertiesPath, str.join('\n', [
      'minecraft_version=26.4', 'mod_version=1.1.0', 'maven_group=r5760',
      '',
    ]))
    self.writeText(self.readmePath, '# r5760 v1.1.0\nA mod.\n')

  def stamp(self, version: str) -> tuple:
    with mock.patch.dict(os.environ, VERSION_INFO=version):
      return self.runScript('version_stamp.py', 'VERSION_INFO')

  def test_stamps_both_files(self) -> None:
    headings = {
      '1.2.0-dev0': '# r5760 v1.2.0-dev0 (development build)',
      '1.2.0-rc1': '# r5760 v1.2.0-rc1 (release candidate)',
      '1.2.0': '# r5760 v1.2.0',
    }
    for version, heading in headings.items():
      with self.subTest(version=version):
        code, output = self.stamp(version)
        self.assertEqual(code, 0, output)
        self.assertEqual(
            self.readText(self.propertiesPath), str.join('\n', [
              'minecraft_version=26.4', 'mod_version=%s' % version,
              'maven_group=r5760', '',
            ]))
        self.assertEqual(self.readText(self.readmePath),
                         '%s\nA mod.\n' % heading)

  def test_missing_line(self) -> None:
    self.writeText(self.propertiesPath, 'minecraft_version=26.4\n')
    code, output = self.stamp('1.2.0')
    self.assertEqual(code, 4)
    self.assertIn("Found no line starting with 'mod_version='", output)

  def test_unset_version(self) -> None:
    code, output = self.stamp('')
    self.assertEqual(code, 2)
    self.assertIn("variable 'VERSION_INFO' to hold", output)
