"""Wanders through a page with the remote and looks after each press whether the frame is on what the remote is on.
   tv-roam.py NAME PRESSES [CENTER]: CENTER is how many presses in a hundred are OK."""
import random, re, subprocess, sys, time, xml.etree.ElementTree as ET
from io import BytesIO
from PIL import Image
name, presses = sys.argv[1], int(sys.argv[2])
center = int(sys.argv[3]) if len(sys.argv) > 3 else 0
adb = subprocess.os.environ.get('ADB', 'adb')
APP = 'com.nuvio.livetv.mobile.debug'
pick = random.Random(name)

def sh(*a, t=25):
    try: return subprocess.run([adb, *a], stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, timeout=t).stdout
    except subprocess.TimeoutExpired: return b''

def look():
    """The words, place and package of what the remote is on, or the reason there is none."""
    text = sh('exec-out', 'uiautomator dump /dev/tty').decode('utf8', 'ignore')
    end = text.find('</hierarchy>')
    if end < 0: return None, 'unread', None
    root = ET.fromstring(text[text.index('<?xml'):end + 12])
    top = next((n.get('package') for n in root.iter('node')), '')
    on = [n for n in root.iter('node') if n.get('focused') == 'true' and n.get('class') != 'android.view.ComposeView']
    if not on: return top, 'nothing', None
    n = on[-1]
    words = ' / '.join(t for t in ((c.get('text') or c.get('content-desc')) for c in n.iter('node')) if t)[:60]
    return n.get('package'), words, list(map(int, re.findall(r'-?\d+', n.get('bounds'))))

def framed(box, image=None):
    """How many of the four sides of [box] have the frame next to them."""
    try: image = image or Image.open(BytesIO(sh('exec-out', 'screencap -p'))).convert('RGB')
    except Exception: return None, None
    w, h = image.size
    l, t, r, b = box
    gold = lambda x, y: 0 <= x < w and 0 <= y < h and abs(image.getpixel((x, y))[0] - 255) < 26 and abs(image.getpixel((x, y))[1] - 198) < 26 and abs(image.getpixel((x, y))[2] - 92) < 40
    sides, near = 0, 18
    for share in (0.5, 0.3, 0.7):
        x, y = int(l + (r - l) * share), int(t + (b - t) * share)
        found = (any(gold(x, t + d) for d in range(-near, near)), any(gold(x, b + d) for d in range(-near, near)),
                 any(gold(l + d, y) for d in range(-near, near)), any(gold(r + d, y) for d in range(-near, near)))
        sides = max(sides, sum(found))
    return sides, image

wrong = pictures = seen = 0
# To know that this can tell a wrong frame from a right one: the place before must no longer have one.
places, before, told, missed = set(), None, 0, 0
steps = []
for i in range(presses):
    n = pick.randrange(100)
    key = 'DPAD_CENTER' if n < center else 'BACK' if n < center + center // 3 else pick.choice(['DPAD_DOWN'] * 4 + ['DPAD_RIGHT'] * 3 + ['DPAD_UP'] * 2 + ['DPAD_LEFT'])
    steps.append(key.replace('DPAD_', ''))
    sh('shell', 'input', 'keyevent', 'KEYCODE_' + key)
    time.sleep(1.0 if key.startswith('DPAD') and key != 'DPAD_CENTER' else 2.5)
    for again in range(3):
        package, words, box = look()
        if package and package != APP: break
        if words == 'unread': continue
        sides, image = framed(box) if box else (0, None)
        # A frame as large as the screen isn't drawn.
        large = box and box[2] - box[0] >= 1840 and box[3] - box[1] >= 970
        if box and (sides is None or sides >= 2) and not large: break
        time.sleep(1)
    else:
        if words == 'unread': print(f'ROAM {name} {i} {key}: could not read the screen'); continue
        wrong += 1
        print(f'WRONG {name} {i} {" ".join(steps[-6:])}: on "{words}" {box}, sides {sides}{", as large as the screen" if large else ""}')
        if pictures < 3:
            pictures += 1
            if image is None: _, image = framed([0, 0, 1, 1])
            if image:
                import base64
                out = BytesIO(); image.resize((1280, 720)).save(out, 'JPEG', quality=72)
                print(f'PICTURE {name}-wrong-{i}.jpg'); text = base64.b64encode(out.getvalue()).decode()
                print('\n'.join(text[k:k + 1000] for k in range(0, len(text), 1000))); print('PICTURE END')
        continue
    if package and package != APP:
        # The keyboard, or out of the app: back to it.
        sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
        if APP.encode() not in sh('shell', 'dumpsys activity activities | grep -m1 ResumedActivity'):
            sh('shell', 'monkey', '-p', APP, '-c', 'android.intent.category.LEANBACK_LAUNCHER', '1'); time.sleep(6)
        continue
    seen += 1
    places.add((words, tuple(box)))
    if before and max(abs(a - b) for a, b in zip(before, box)) > 60 and image:
        if framed(before, image)[0] >= 2: missed += 1
        else: told += 1
    before = box
print(f'ROAMED {name}: {seen} right, {wrong} wrong of {presses}, {len(places)} places; the place before had no frame {told} times, seemed to have one {missed} times')
print('  ' + ' | '.join(sorted({w for w, _ in places}))[:900])
sys.stdout.flush()
