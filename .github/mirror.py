"""Import new public T-GIT releases. Without --publish, only verify sources."""
import argparse
import hashlib
import json
import os
import re
import subprocess
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.parse import quote
from urllib.request import urlopen

REPO = os.getenv('GITHUB_REPOSITORY', 'etantsev/like-paper')
SOURCE = f'https://git.tantsev.ru/api/v1/repos/{REPO}'
TARGET = f'repos/{REPO}'


def get(url):
    with urlopen(url, timeout=30) as response:
        return json.load(response)


def github(path, method='GET', **fields):
    cmd = ['gh', 'api', f'{TARGET}/{path}', '-X', method]
    if fields:
        cmd += ['--input', '-']
    return json.loads(subprocess.check_output(cmd, input=json.dumps(fields).encode()))


def releases(fetch, separator):
    page = 1
    while batch := fetch(f'releases?{separator}=30&page={page}'):
        yield from batch
        page += 1


def verify(release, directory):
    assets = release['assets'] or []
    if REPO == 'etantsev/like-paper' and not any(a['name'].endswith('.apk') for a in assets):
        raise ValueError('Missing APK')
    files = {}
    for asset in assets:
        name = asset['name']
        if not re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9._-]*', name) or name in files:
            raise ValueError('Invalid or duplicate asset name')
        url = asset['browser_download_url']
        if not url.startswith(f'https://git.tantsev.ru/{REPO}/releases/download/'):
            raise ValueError('Unexpected asset URL')
        digest = hashlib.sha256()
        path = directory / name
        with urlopen(url, timeout=60) as response, path.open('xb') as out:
            while chunk := response.read(1024 * 1024):
                digest.update(chunk)
                out.write(chunk)
        if path.stat().st_size != asset['size'] or digest.hexdigest() not in release['body'].lower():
            raise ValueError(f'Size or SHA-256 mismatch: {name}')
        files[name] = 'sha256:' + digest.hexdigest()
        print(name, files[name])
    return files


def sync(release, existing, publish):
    tag = release['tag_name']
    encoded = quote(tag, safe='')
    draft = existing.get(tag)
    if draft and not draft['draft']:
        return  # Never overwrite published binaries.
    marker = f'<!-- T-GIT:{REPO}:{release["id"]} -->'
    if draft and marker not in (draft['body'] or ''):
        raise ValueError(f'Unmanaged draft: {tag}')
    commit = get(f'{SOURCE}/tags/{encoded}')['commit']['sha']
    ref = f'commits/refs/tags/{encoded}'
    target = github(ref) if publish else get(f'https://api.github.com/{TARGET}/{ref}')
    if target['sha'] != commit:
        raise ValueError(f'Tag mismatch: {tag}')
    with TemporaryDirectory() as tmp:
        files = verify(release, Path(tmp))
        if not publish:
            return
        fields = dict(tag_name=tag, name=release['name'], body=release['body'],
                      prerelease=release['prerelease'])
        if not draft:
            draft = github('releases', 'POST', tag_name=tag, body=marker, draft=True)
        endpoint = f'releases/{draft["id"]}'
        if files:
            subprocess.run(['gh', 'release', 'upload', '--repo', REPO, '--clobber', '--',
                            tag, *(str(Path(tmp) / name) for name in files)], check=True)
        uploaded = github(endpoint)['assets']
        if {a['name']: a['digest'] for a in uploaded} != files:
            raise ValueError('GitHub asset verification failed')
        print(github(endpoint, 'PATCH', draft=False, **fields)['html_url'])


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--publish', action='store_true')
    publish = parser.parse_args().publish
    source = releases(lambda path: get(f'{SOURCE}/{path}'), 'limit')
    existing = {r['tag_name']: r for r in releases(github, 'per_page')} if publish else {}
    for release in sorted(source, key=lambda r: r['id']):
        if not release['draft']:
            sync(release, existing, publish)
