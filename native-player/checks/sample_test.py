import subprocess
from sample import decode


def sample(audio):
    args = ['ffmpeg', '-v', 'error', '-f', 'lavfi', '-i', 'testsrc2=size=320x180:rate=12']
    if audio:
        args += ['-f', 'lavfi', '-i', 'sine=440', '-c:a', 'aac', '-metadata:s:a:0', 'language=eng']
    return subprocess.check_output(args + ['-t','2','-c:v','libx264','-f','matroska','pipe:1'])


assert decode(b'<html>bad link</html>') is None
assert decode(sample(False)) is None
assert decode(sample(True)) == dict(resolution='320x180', codec='h264', audio=['eng'], subs=[])
print('PASS: rejects HTML and silent video, decodes both tracks and reads language')

import tempfile
with tempfile.NamedTemporaryFile(suffix='.mp4') as temp:
    subprocess.run(['ffmpeg','-v','error','-y','-f','lavfi','-i','testsrc2=size=320x180:rate=12',
                    '-f','lavfi','-i','sine=440','-t','2','-c:v','libx264','-c:a','aac',temp.name],check=True)
    assert decode(None,temp.name)['resolution']=='320x180'
    print('PASS: seekable MP4 with trailing sample tables')
