#!/usr/bin/env python3
"""Compile/test the Java core locally; does not launch, approve or install mods."""
from pathlib import Path
import os,subprocess,tempfile
ROOT=Path(__file__).resolve().parents[1]
GAME=ROOT.parents[1]/'projectzomboid'
jdk=Path(os.environ.get('PZ_NEEDS_JDK', ROOT.parent/'toolchain/jdk-25'))
def tool(name):
    path=jdk/'bin'/name
    if not path.is_file(): raise SystemExit('JDK 25 required; set PZ_NEEDS_JDK')
    return str(path)
build=ROOT/'build';build.mkdir(exist_ok=True)
cp=os.pathsep.join(map(str,(GAME/'ZombieBuddy.jar',GAME/'projectzomboid.jar')))
jar=ROOT/'42/media/java/client/PZNeedsPlus.jar';jar.parent.mkdir(parents=True,exist_ok=True)
# Fresh classes on every build; publish the artifact only after passing tests.
with tempfile.TemporaryDirectory(prefix='java-',dir=build) as work:
    work=Path(work);classes=work/'classes';tests=work/'tests'
    classes.mkdir();tests.mkdir()
    sources=sorted((ROOT/'src/main/java').rglob('*.java'))
    subprocess.run([tool('javac'),'--release','17','-encoding','UTF-8','-cp',cp,'-d',str(classes),*map(str,sources)],check=True)
    subprocess.run([tool('javac'),'--release','17','-cp',str(classes),'-d',str(tests),*map(str,(ROOT/'src/test/java').rglob('*.java'))],check=True)
    for test in sorted((ROOT/'src/test/java').rglob('*Test.java')):
        name='.'.join(test.relative_to(ROOT/'src/test/java').with_suffix('').parts)
        subprocess.run([tool('java'),'-ea','-cp',os.pathsep.join(map(str,(classes,tests))),name],check=True)
    staged=work/'PZNeedsPlus.jar'
    subprocess.run([tool('jar'),'--create','--date=2020-01-01T00:00:00Z','--file',str(staged),'-C',str(classes),'.'],check=True)
    staged.replace(jar)
print('Built',jar)
