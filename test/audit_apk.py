"""Fail closed on unexpected contents of a signed like-paper APK (Python 3)."""
import re
import struct
import subprocess
import sys
from pathlib import Path
from zipfile import ZipFile


def require(condition, message):
    if not condition:
        raise SystemExit('APK audit failed: ' + message)


def class_names(dex):
    def word(offset):
        return struct.unpack_from('<I', dex, offset)[0]

    require(dex[:4] == b'dex\n', 'unexpected DEX format')
    strings, types, definitions = word(60), word(68), word(100)
    for index in range(word(96)):
        type_id = word(definitions + 32 * index)
        string_id = word(types + 4 * type_id)
        start = word(strings + 4 * string_id)
        while dex[start] & 128:  # skip ULEB128 length
            start += 1
        yield dex[start + 1:dex.index(b'\0', start + 1)].decode('ascii')


apk, aapt = sys.argv[1:]
with ZipFile(apk) as archive:
    names = archive.namelist()
    require(len(names) == len(set(names)), 'duplicate entries')
    for name in names:
        require(name in {'AndroidManifest.xml', 'resources.arsc', 'classes.dex', 'LICENSE'}
                or re.fullmatch(r'res/(drawable|mipmap)/[a-z0-9_]+\.xml|META-INF/[A-Z0-9_-]+\.(MF|SF|RSA|EC|DSA)', name), name)
    require(archive.read('LICENSE') == Path('LICENSE').read_bytes(), 'license mismatch')
    classes = set(class_names(archive.read('classes.dex')))
    require('Lru/tantsev/likepaper/Main;' in classes, 'missing Main')
    for cls in classes:
        require(re.fullmatch(r'Lru/tantsev/likepaper/(?!Check\b|FlowTest\b|Pair\b)[\w$-]+;'
                             r'|Lmoe/shizuku/api/BinderContainer(?:[$-][\w$-]+)?;', cls), cls)

allowed = {'android.permission.' + p for p in (
    'RECEIVE_BOOT_COMPLETED', 'POST_NOTIFICATIONS', 'WRITE_SECURE_SETTINGS',
    'PACKAGE_USAGE_STATS', 'SYSTEM_ALERT_WINDOW', 'FOREGROUND_SERVICE', 'FOREGROUND_SERVICE_SPECIAL_USE')}
allowed.add('moe.shizuku.manager.permission.API_V23')
report = subprocess.check_output([aapt, 'dump', 'permissions', apk], text=True)
permissions = set(re.findall(r"uses-permission[^:]*:\s*name='([^']+)'", report))
require(permissions == allowed, 'permission changes: ' + str(permissions ^ allowed))
print(f'APK audit OK: {len(classes)} classes, {len(permissions)} permissions, MIT')
