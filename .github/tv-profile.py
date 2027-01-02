"""Says where the time of the app's main thread goes, from a trace made with "am profile start --sampling"."""
import collections, struct, sys

data = open(sys.argv[1], 'rb').read()
end = data.index(b'*end\n') + 5
threads, methods, part = {}, {}, ''
for line in data[:end].decode('utf-8', 'replace').split('\n'):
    if line.startswith('*'): part = line
    elif part == '*threads' and '\t' in line: i, n = line.split('\t', 1); threads[int(i)] = n
    elif part == '*methods' and '\t' in line:
        f = line.split('\t'); methods[int(f[0], 16)] = (f[1] + '.' + f[2]).replace('androidx.compose.', 'axc.').replace('com.nuvio.app.', '')
at = data.index(b'SLOW', end)
version, offset = struct.unpack_from('<HH', data, at + 4)
size = struct.unpack_from('<H', data, at + 16)[0] if version >= 3 else 10 if version == 1 else 14 if version == 3 else 10
main = next(i for i, n in threads.items() if n == 'main')
stack, own, whole, last = [], collections.Counter(), collections.Counter(), None
busy = collections.Counter()
for p in range(at + offset, len(data) - size + 1, size):
    thread, method, t = struct.unpack_from('<HII', data, p)
    if thread != main:
        continue
    action, method = method & 3, method & ~3
    if last is not None and stack:
        d = t - last
        own[stack[-1]] += d
        for m in set(stack): whole[m] += d
    last = t
    if action == 0: stack.append(method)
    elif stack:
        if method in stack:
            while stack.pop() != method: pass
total = sum(own.values()) or 1
print(f'main thread worked {total / 1000:.0f} ms')
name = lambda m: methods.get(m, hex(m))
print('OWN'); [print(f'{100 * v / total:5.1f}% {name(m)}') for m, v in own.most_common(35)]
print('WHOLE, the app only')
n = 0
for m, v in whole.most_common():
    if 'axc.' in name(m) or name(m).startswith(('android.', 'java.', 'com.android', 'dalvik', 'kotlin')): continue
    print(f'{100 * v / total:5.1f}% {name(m)}'); n += 1
    if n == 70: break
print('WHOLE, the toolkit')
[print(f'{100 * v / total:5.1f}% {name(m)}') for m, v in whole.most_common(60) if 'axc.' in name(m)]
