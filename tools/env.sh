# source file ini: adb khusus emulator jejak_test
export MSYS_NO_PATHCONV=1
ADB="$(cygpath -m "$LOCALAPPDATA")/Android/Sdk/platform-tools/adb.exe"
adb() { "$ADB" -s emulator-5580 "$@"; }
shot() { adb exec-out screencap -p > "build/shots/$1.png"; }
# ketuk elemen berdasarkan teks atau content-desc
tap() { tap1 "$1" 2>/dev/null || tap1 "$1" 2>/dev/null || tap1 "$1"; }
tap1() { adb exec-out uiautomator dump /dev/tty 2>/dev/null | python -c "
import sys,re
s=sys.stdin.buffer.read().decode('utf8','ignore'); t=sys.argv[1]
for m in re.finditer(r'<node [^>]*>',s):
    n=m.group(0)
    if 'text=\"'+t+'\"' in n or 'content-desc=\"'+t+'\"' in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds=\"([^\"]*)\"',n).group(1)))); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
else: print('TIDAK ADA',t,file=sys.stderr)
" "$1" | tr -d '\r' | { read -r x y && adb shell input tap $x $y; }; }
tapre () 
{ 
    adb exec-out uiautomator dump /dev/tty 2> /dev/null | python -c "
import sys,re
s=sys.stdin.buffer.read().decode('utf8','ignore')
for n in re.findall(r'<node [^>]*>',s):
    if re.search(r'(?:text|content-desc)=\"'+sys.argv[1],n):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds=\"([^\"]*)\"',n).group(1))));print((a[0]+a[2])//2,(a[1]+a[3])//2);break
else: print('0 0');print('TIDAK ADA',sys.argv[1],file=sys.stderr)" "$1" | tr -d '\r' | { 
        read -r x y;
        adb shell input tap $x $y
    }
}
