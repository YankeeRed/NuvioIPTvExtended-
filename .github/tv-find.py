"""Finds what has the given words on the screen and prints the middle of it. Without words: lists everything readable."""
import re, sys, xml.etree.ElementTree as ET
words = ' '.join(sys.argv[2:]).lower()
items = []
for node in ET.parse(sys.argv[1]).iter('node'):
    label = (node.get('text') or node.get('content-desc') or '').strip().replace('\n', ' ')
    box = list(map(int, re.findall(r'-?\d+', node.get('bounds', ''))))
    if label and len(box) == 4 and box[2] > box[0] and box[3] > box[1]:
        items.append((label, (box[0] + box[2]) // 2, (box[1] + box[3]) // 2, node.get('focused') == 'true'))
if words == '--spots':
    for n in ET.parse(sys.argv[1]).iter('node'):
        if n.get('focusable') == 'true':
            inside = [c.get('text') or c.get('content-desc') for c in n.iter('node')]
            print('   can', n.get('bounds'), n.get('enabled'), ' / '.join(t for t in inside if t)[:60])
    sys.exit()
if words == '--focused':
    spots = [n for n in ET.parse(sys.argv[1]).iter('node') if n.get('focused') == 'true']
    for n in spots:
        inside = [c.get('text') or c.get('content-desc') for c in n.iter('node')]
        print('   at', n.get('bounds'), n.get('class', '').split('.')[-1], ' / '.join(t for t in inside if t)[:80])
    if not spots: print('   at nothing')
    sys.exit()
if not words:
    print(' | '.join(i[0][:40] + ('*' if i[3] else '') for i in items))
    sys.exit()
for fits in (lambda l: l == words, lambda l: l.startswith(words), lambda l: words in l):
    for label, x, y, _ in items:
        if fits(label.lower()):
            print(x, y)
            sys.exit()
sys.exit(1)
