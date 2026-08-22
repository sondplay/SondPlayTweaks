#!/usr/bin/env python3
"""
Checks that every mixin here still points at something that exists.

WHY THIS RUNS ON EVERY BUILD. Both mixin configs set injectors.defaultRequire to 0, which is
deliberate: a mod that is present but a different version than a patch was written against should
lose that one patch and log it, not take the game down. The cost of that choice is that a patch
aimed at a method or a call site which no longer exists does nothing at all, quietly, and looks
exactly like a patch that is working.

The log cannot tell you. A counter only helps for the patches that have one. This can, because
every fact it needs is in the jar sitting in the mods folder.

Three things are checked, per injector:

  the target class exists in some installed jar
  the method named in method= is declared on it
  the call site, field or literal named in @At(target=) or @Constant is present in that method

Absent mods are skipped rather than reported: patching a mod you do not have is the normal case,
and shouting about it would train everyone to ignore the output.

Exits 0 always. This informs a decision, it does not make one.
"""
import glob, io, os, re, subprocess, sys, zipfile

SRC = 'src/main/java/com/sondplay/tweaks/mixins'
MODS = os.environ.get('MODS') or ''
if not MODS or not os.path.isdir(MODS):
    print("  audit: MODS nao aponta pra uma pasta; pulando")
    sys.exit(0)

index = {}
for jar in glob.glob(os.path.join(MODS, '*.jar')):
    try:
        with zipfile.ZipFile(jar) as z:
            for n in z.namelist():
                if n.endswith('.class'):
                    index.setdefault(n[:-6].replace('/', '.'), jar)
    except Exception:
        pass

work = '/tmp/sondplaytweaks-audit'
os.makedirs(work, exist_ok=True)
cache = {}

def disasm(cls):
    if cls in cache: return cache[cls]
    jar = index.get(cls)
    if not jar:
        cache[cls] = None
        return None
    with zipfile.ZipFile(jar) as z:
        z.extract(cls.replace('.', '/') + '.class', work)
    out = subprocess.run(['javap', '-p', '-c', '-cp', work, cls],
                         capture_output=True, text=True).stdout
    cache[cls] = out
    return out

def method_body(cls, method):
    out = disasm(cls)
    if out is None: return None
    if method == '*': return out          # curinga do Mixin: todos os metodos
    keep, on = [], False
    for line in out.splitlines():
        if re.match(r'^  [a-zA-Z<].*\(', line):
            on = re.search(r'\b' + re.escape(method) + r'\(', line) is not None
        if on: keep.append(line)
    return '\n'.join(keep) if keep else None

problems = []
for path in sorted(glob.glob(SRC + '/**/*.java', recursive=True)):
    src = io.open(path, encoding='utf-8').read()
    name = os.path.basename(path)
    tg = re.search(r'targets\s*=\s*\{?([^)}]*)\}?\s*[,)]', src)
    if not tg:
        continue                           # alvo vanilla/Forge: sempre presente
    classes = re.findall(r'"([a-zA-Z0-9_.$]+)"', tg.group(1))
    classes = [c for c in classes if c in index]   # mod ausente nao e problema
    if not classes:
        continue

    for block in re.split(r'@(?:Inject|Redirect|ModifyArg|ModifyConstant|ModifyVariable)', src)[1:]:
        block = block[:600]
        m = re.search(r'method\s*=\s*"([^"]+)"', block)
        if not m: continue
        method = m.group(1).split('(')[0]

        needles = []
        for target in re.findall(r'target\s*=\s*"([^"]+)"', block):
            member = re.search(r';([a-zA-Z0-9_$]+)[(:]', target)
            if member: needles.append(('injection point', member.group(1)))
        const = re.search(r'intValue\s*=\s*(\d+)', block)
        if const: needles.append(('constant', const.group(1)))

        for cls in classes:
            body = method_body(cls, method)
            if body is None:
                problems.append((name, cls, method, 'method not declared', ''))
                continue
            for kind, needle in needles:
                if kind == 'constant':
                    if not re.search(r'(?:bipush|sipush|ldc\w*)\s+#?\d*\s*' + needle + r'\b', body):
                        problems.append((name, cls, method, 'constant absent', needle))
                elif needle not in body:
                    problems.append((name, cls, method, 'injection point absent', needle))

if problems:
    print("  audit: %d injector(s) point at something that is not there —" % len(problems))
    print("         these apply to nothing and say nothing, because defaultRequire is 0:")
    for row in problems:
        print("         %-30s %-44s %-22s %s %s" % row)
else:
    print("  audit: every injector still resolves against the installed jars")
sys.exit(0)
