#!/usr/bin/python3
"""Watches TVs announce Wireless debugging on the network (mDNS, through avahi), for dev/tv-cleanup-e2e.cjs; test only.

Prints "ready" once the present announcements are known. The first TV to go silent after that is the one watched: prints
"off" when it goes, "on" when it comes back, and ends. Exit 1 when DEADLINE seconds pass first.
Run:  dev/tv-wireless-watch.py [DEADLINE]     (needs python3-dbus and python3-gi)
"""
import sys

if '-h' in sys.argv or '--help' in sys.argv:
    sys.exit(print(__doc__))
import dbus
import dbus.mainloop.glib
from gi.repository import GLib

dbus.mainloop.glib.DBusGMainLoop(set_as_default=True)
bus, loop = dbus.SystemBus(), GLib.MainLoop()
present, steps, watched, ready = {}, [], None, False


def tv(name):
    return str(name).rpartition('-')[0]   # adb-SERIAL-abc123: the last part may change


def changed(*args, member=None):
    global watched, ready
    if member == 'AllForNow' and not ready:
        ready = True
        print('ready', flush=True)
    if member not in ('ItemNew', 'ItemRemove'):
        return
    where, name = (int(args[0]), int(args[1])), tv(args[2])   # one announcement per network interface and protocol
    before = bool(present.get(name))
    (present.setdefault(name, set()).add if member == 'ItemNew' else present.setdefault(name, set()).discard)(where)
    now = bool(present[name])
    if not ready or now == before or (watched or name) != name or (watched is None and now):
        return
    watched = name
    steps.append('on' if now else 'off')
    print(steps[-1], flush=True)
    if steps == ['off', 'on']:
        loop.quit()


bus.add_signal_receiver(changed, dbus_interface='org.freedesktop.Avahi.ServiceBrowser', member_keyword='member')
server = dbus.Interface(bus.get_object('org.freedesktop.Avahi', '/'), 'org.freedesktop.Avahi.Server')
server.ServiceBrowserNew(-1, -1, '_adb-tls-connect._tcp', 'local', dbus.UInt32(0))
GLib.timeout_add_seconds(int(sys.argv[1]) if len(sys.argv) > 1 else 180, loop.quit)
loop.run()
if steps != ['off', 'on']:
    sys.exit('deadline: saw ' + (', '.join(steps) or 'nothing'))
