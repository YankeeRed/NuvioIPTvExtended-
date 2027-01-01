"""Finds what has the given words on the screen and prints the middle of it. Without words: lists everything readable."""
import re, sys, xml.etree.ElementTree as ET
words = ' '.join(sys.argv[2:]).lower()
items = []
for node in ET.parse(sys.argv[1]).iter('node'):
    label = (node.get('text') or node.get('content-desc') or '').strip().replace('\n', ' ')
    box = list(map(int, re.findall(r'-?\d+', node.get('bounds', ''))))
    if label and len(box) == 4 and box[2] > box[0] and box[3] > box[1]:
        items.append((label, (box[0] + box[2]) // 2, (box[1] + box[3]) // 2, node.get('focused') == 'true'))
if not words:
    print(' | '.join(i[0][:40] + ('*' if i[3] else '') for i in items))
    sys.exit()
for fits in (lambda l: l == words, lambda l: l.startswith(words), lambda l: words in l):
    for label, x, y, _ in items:
        if fits(label.lower()):
            print(x, y)
            sys.exit()
sys.exit(1)
