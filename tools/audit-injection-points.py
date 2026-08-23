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

IT HAS TO BE FAST OR IT WILL BE TURNED OFF. The first version called javap once per target class,
and every call starts a JVM: thirty-five mixins came to nearly two minutes of build time, which is
long enough that somebody comments out the line and the check stops existing. Everything is
extracted first and disassembled in a single call. The class index is cached beside it, keyed on
the name, size and mtime of every jar, so a build that changes no mods does not rebuild it.
"""
import glob, hashlib, io, json, os, re, subprocess, sys, zipfile

SRC = 'src/main/java/com/sondplay/tweaks/mixins'
MODS = os.environ.get('MODS') or ''
if not MODS or not os.path.isdir(MODS):
    print("  audit: MODS nao aponta pra uma pasta; pulando")
    sys.exit(0)

TEMP = os.environ.get('TEMP') or '/tmp'
jars = sorted(glob.glob(os.path.join(MODS, '*.jar')))
sig = hashlib.md5(repr([(os.path.basename(j), os.path.getsize(j), int(os.path.getmtime(j)))
                        for j in jars]).encode()).hexdigest()
cache_path = os.path.join(TEMP, 'sondplaytweaks-class-index.json')

index = None
try:
    with io.open(cache_path, encoding='utf-8') as f:
        blob = json.load(f)
    if blob.get('sig') == sig:
        index = blob['index']
except Exception:
    pass

if index is None:
    index = {}
    for jar in jars:
        try:
            with zipfile.ZipFile(jar) as z:
                for n in z.namelist():
                    if n.endswith('.class'):
                        index.setdefault(n[:-6].replace('/', '.'), jar)
        except Exception:
            pass
    try:
        with io.open(cache_path, 'w', encoding='utf-8') as f:
            f.write(json.dumps({'sig': sig, 'index': index}))
    except Exception:
        pass

work = os.path.join(TEMP, 'sondplaytweaks-audit')
os.makedirs(work, exist_ok=True)

sources = {}
for path in sorted(glob.glob(SRC + '/**/*.java', recursive=True)):
    sources[path] = io.open(path, encoding='utf-8').read()

wanted = set()
for src in sources.values():
    tg = re.search(r'targets\s*=\s*\{?([^)}]*)\}?\s*[,)]', src)
    if tg:
        wanted.update(c for c in re.findall(r'"([a-zA-Z0-9_.$]+)"', tg.group(1)) if c in index)

present = []
for cls in sorted(wanted):
    try:
        with zipfile.ZipFile(index[cls]) as z:
            z.extract(cls.replace('.', '/') + '.class', work)
        present.append(cls)
    except Exception:
        pass

dumps = {}
if present:
    out = subprocess.run(['javap', '-p', '-c', '-cp', work] + present,
                         capture_output=True, text=True).stdout
    current, lines = None, []
    for line in out.splitlines():
        head = re.match(r'^(?:public |final |abstract |static |)*(?:class|interface) '
                        r'([a-zA-Z0-9_.$]+)', line)
        if head:
            if current:
                dumps[current] = os.linesep.join(lines)
            current, lines = head.group(1), []
        if current is not None:
            lines.append(line)
    if current:
        dumps[current] = os.linesep.join(lines)


def method_body(cls, method):
    out = dumps.get(cls)
    if out is None:
        return None
    if method == '*':
        return out                       # curinga do Mixin: todos os metodos
    keep, on = [], False
    for line in out.splitlines():
        if re.match(r'^  [a-zA-Z<].*\(', line):
            on = re.search(r'\b' + re.escape(method) + r'\(', line) is not None
        if on:
            keep.append(line)
    return os.linesep.join(keep) if keep else None


problems = []
for path, src in sources.items():
    name = os.path.basename(path)
    tg = re.search(r'targets\s*=\s*\{?([^)}]*)\}?\s*[,)]', src)
    if not tg:
        continue                          # alvo vanilla/Forge: sempre presente
    classes = [c for c in re.findall(r'"([a-zA-Z0-9_.$]+)"', tg.group(1)) if c in index]
    if not classes:
        continue                          # mod ausente nao e problema

    for block in re.split(r'@(?:Inject|Redirect|ModifyArg|ModifyConstant|ModifyVariable)', src)[1:]:
        block = block[:600]
        # method= takes either of the two forms Mixin takes: one string, or a list of them. Only the
        # first was recognised, so an injector written as a list left this loop unchecked -- quietly,
        # which is the one thing this tool exists not to do.
        m = re.search(r'method\s*=\s*(\{[^}]*\}|"[^"]+")', block)
        if not m:
            continue
        methods = [x.split('(')[0] for x in re.findall(r'"([^"]+)"', m.group(1))]
        if not methods:
            continue

        needles = []
        for target in re.findall(r'target\s*=\s*"([^"]+)"', block):
            member = re.search(r';([a-zA-Z0-9_$]+)[(:]', target)
            if member:
                needles.append(('injection point', member.group(1)))
        const = re.search(r'intValue\s*=\s*(\d+)', block)
        if const:
            needles.append(('constant', const.group(1)))

        for cls in classes:
            for method in methods:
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
