set -eu
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
A=$ANDROID_HOME/platforms/android-35/android.jar
S=android/app/src/main
mkdir -p gen classes
aapt2 compile --dir "$S/res" -o res.zip
aapt2 link -I "$A" --manifest "$S/AndroidManifest.xml" --java gen -A "$S/assets" --min-sdk-version 24 --target-sdk-version 35 --version-code 70300 --version-name 7.3.0 -o base.apk res.zip
javac -source 8 -target 8 -encoding UTF-8 -bootclasspath "$A:$ANDROID_HOME/build-tools/35.0.0/core-lambda-stubs.jar" -d classes $(find gen "$S/java" -name '*.java')
d8 --min-api 24 --lib "$A" $(find classes -name '*.class')
zip -q base.apk classes.dex
zipalign -f 4 base.apk aligned.apk
apksigner verify --verbose releases/Drayven.apk
zipalign -c 4 releases/Drayven.apk
python - <<'PY'
from zipfile import ZipFile
with ZipFile('aligned.apk') as build, ZipFile('releases/Drayven.apk') as release:
    for name in build.namelist():
        if name != 'classes.dex' and build.read(name) != release.read(name):
            raise SystemExit('Resource mismatch: '+name)
PY
