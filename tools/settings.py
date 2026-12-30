#!/usr/bin/env python3
"""Takes Seirama TV's settings off a TV, or puts them on one, over adb.

On the TV: Home Settings > Export settings writes seiramatv-settings.json, and Home Settings > Import settings reads it.
This tool only carries that file between the TV and this computer, so a reinstall, a factory reset or another TV
doesn't mean choosing everything again. Your choices only: never a key or a token, and no photos.

  python3 tools/settings.py <TV-IP> pull [file]    # after Export settings on the TV; file defaults to seiramatv-settings.json
  python3 tools/settings.py verify file          # local format, size, count and checksum
  python3 tools/settings.py <TV-IP> push [file]    # then Import settings on the TV

Needs adb (the Android platform tools) and USB debugging on the TV, as for installing the app.
"""
import json
import tempfile
import hashlib
import os
import shutil
import subprocess
import sys
import time

PACKAGE = 'app.seirama.tv'
NAME = 'seiramatv-settings.json'
REMOTE = '/sdcard/Android/data/%s/files/%s' % (PACKAGE, NAME)
# Where the shell can't open the app's folder in Android/data (some Android 11 builds, Fire OS 8), the app hands the
# file over through this provider (BackupFile): content read gives it, content write replaces it.
URI = 'content://app.seirama.tv.backup/file'
STAGED = '/data/local/tmp/seiramatv-settings'   # the file on its way to BackupFile (adb's shell can always write here)
SERIAL = []


def adb(*args, **kw):
    kw.setdefault('stdin', subprocess.DEVNULL)
    return subprocess.run(['adb'] + SERIAL + list(args), capture_output=True, **kw)


def text(r):
    return (r.stdout.decode('utf-8', 'replace') + r.stderr.decode('utf-8', 'replace')).strip()


def is_settings(data):
    if not data or len(data) > 65536:
        return False
    try:
        d = json.loads(data.decode('utf-8'))
    except (ValueError, RecursionError):
        return False
    return isinstance(d, dict) and any(type(d.get(k)) is int and d[k] == 1 for k in ('seiramatv', 'freemytv')) and isinstance(d.get('settings'), dict)


def fetch():
    with tempfile.TemporaryDirectory() as tmp:
        path = os.path.join(tmp, NAME)
        if adb('pull', REMOTE, path).returncode == 0:
            with open(path, 'rb') as f:
                return f.read(65537)
    result = adb('exec-out', 'content', 'read', '--uri', URI)
    return result.stdout if result.returncode == 0 else b''


def verify(data):
    if not is_settings(data):
        print('Missing, damaged or unsupported export. Keep the current installation.')
        return 1
    count = len(json.loads(data.decode('utf-8'))['settings'])
    print('Verified format and size. Settings: %d. SHA-256: %s' % (count, hashlib.sha256(data).hexdigest()))
    return 0


def pull(local):
    data = fetch()
    if not is_settings(data) or data != fetch():
        print('No stable settings file. Choose Home Settings > Export settings on the TV first.')
        return 1
    try:
        with open(local, 'xb') as f:
            f.write(data)
            f.flush()
            os.fsync(f.fileno())
        with open(local, 'rb') as f:
            if f.read() != data:
                print('Backup verification failed. Keep the current installation.')
                return 1
    except FileExistsError:
        print('A backup already exists. Choose a new filename.')
        return 1
    except OSError:
        print('Could not save the backup. Check permissions and free space.')
        return 1
    return verify(data)


def push(local):
    with open(local, 'rb') as f:
        data = f.read()
    adb('shell', 'mkdir', '-p', os.path.dirname(REMOTE))
    if not is_settings(data):
        return 1
    r = adb('push', local, REMOTE)
    if r.returncode == 0:
        if fetch() == data:
            return 0
        print('The copy on the TV differs. Do not import it.')
        return 1
    # Through the app: read from a file on the TV, as tools/photos.py does (fed by `adb exec-in`, `content write` can
    # lose the end of what it's sent, #380).
    staged = adb('push', local, STAGED)
    if staged.returncode == 0:
        adb('shell', "content write --uri '%s' < %s; rm -f %s" % (URI, STAGED, STAGED))
        # `content write` says nothing of what the app did, and the app takes the file a moment after the write ends:
        # read it back to know it arrived whole.
        for _ in range(10):
            back = adb('exec-out', 'content', 'read', '--uri', URI)
            if back.returncode == 0 and back.stdout == data:
                return 0
            time.sleep(0.3)
    print('Could not copy it to the TV. adb said: ' + text(r))
    return 1


def main():
    global SERIAL
    args = sys.argv[1:]
    if len(args) == 2 and args[0] == 'verify':
        try:
            with open(args[1], 'rb') as f:
                return verify(f.read(65537))
        except OSError:
            print('Cannot read the backup.')
            return 1
    if len(args) < 2 or args[1] not in ('pull', 'push'):
        print(__doc__)
        return 0 if not args else 2
    if not shutil.which('adb'):
        print('adb not found: install the Android platform tools (see the README).')
        return 1
    target = args[0] if ':' in args[0] else args[0] + ':5555'
    out = subprocess.run(['adb', 'connect', target], capture_output=True, text=True, stdin=subprocess.DEVNULL)
    if 'connected' not in out.stdout:
        print('Could not connect to %s: %s' % (target, (out.stdout + out.stderr).strip()))
        return 1
    SERIAL = ['-s', target]
    if 'package:' + PACKAGE not in adb('shell', 'pm', 'list', 'packages', PACKAGE).stdout.decode('utf-8', 'replace').splitlines():
        print('Seirama TV is not installed on this TV.')
        return 1
    local = args[2] if len(args) > 2 else NAME
    if args[1] == 'pull':
        code = pull(local)
        if code == 0:
            print('Saved %s. Keep it: Import settings on a TV restores it.' % local)
        return code
    try:
        with open(local, 'rb') as f:
            ok = is_settings(f.read())
    except OSError as e:
        print('Could not read %s: %s' % (local, e))
        return 1
    if not ok:
        print('%s is not a supported settings export.' % local)
        return 1
    code = push(local)
    if code == 0:
        print('Sent. Use Import in initial setup on the TV. For Seirama TV files you can also use Home Settings > Import settings.')
    return code


if __name__ == '__main__':
    sys.exit(main())
