#!/usr/bin/env python3
"""Print a phone-cast group recipe for the MKV device test (docs/testing/2026-12-18-nest-mkv-conversion.md).

Usage: dev/mkv-phone-cast-recipe.py APK_INPUT FIXTURE_ALIAS [DURATION_SECONDS] > recipe.json

APK_INPUT is the frozen APK the coordinator holds (`<sha256>.apk`, as `task deploy` prints it). FIXTURE_ALIAS is
one of the debug manifest's StreamFixture_* aliases, for example StreamFixture_H264Aac; the group starts on that
activity, so the stream page opens with that fixture chosen and no picker takes the foreground.
"""
import json
import sys

PHONE, NEST = 'phone-pixel-8-pro', 'nest-14cbd06f-a0d2-a5e5-b826-0acf6c04a1e4'


def main(argv):
    if len(argv) in (0, 1) or argv[0] in ('-h', '--help') or len(argv) > 3:
        print(__doc__.strip())
        return 0 if argv and argv[0] in ('-h', '--help') else 2
    apk, alias = argv[0], argv[1]
    duration = int(argv[2]) if len(argv) == 3 else 1800
    if not (apk.endswith('.apk') and alias.startswith('StreamFixture_') and 5 <= duration <= 1800):
        print('APK_INPUT must end in .apk, FIXTURE_ALIAS start with StreamFixture_, DURATION be 5..1800', file=sys.stderr)
        return 2
    print(json.dumps({'phone': {'device': PHONE, 'app': 'homeboard-tv', 'apk': apk, 'app_logs': 'required',
                                'activity': 'com.gathin.tvhome.' + alias},
                      'receivers': [NEST], 'duration': duration, 'acquisition_timeout': 900}, indent=2))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
