set -eu
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
A=$ANDROID_HOME/platforms/android-35/android.jar
S=android/app/src/main
mkdir -p gen classes
aapt2 compile --dir "$S/res" -o res.zip
python3 scripts/atlas.py "$S/assets" packed-assets
aapt2 link -I "$A" --manifest "$S/AndroidManifest.xml" --java gen -A packed-assets --min-sdk-version 24 --target-sdk-version 35 --version-code 120000 --version-name 12.0.0 -o base.apk res.zip
curl -fsSL --retry 3 https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.39.0/ecj-3.39.0.jar -o ecj.jar
echo '01f5a92ac19bb2b3bf85e295a68f2c73c264369109158b566ce9b490af982948  ecj.jar' | sha256sum -c -
java -jar ecj.jar -nowarn -1.8 -encoding UTF-8 -bootclasspath "$A:$ANDROID_HOME/build-tools/35.0.0/core-lambda-stubs.jar" -d classes $(find gen "$S/java" -name '*.java')
d8 --min-api 24 --lib "$A" $(find classes -name '*.class')
zip -q base.apk classes.dex
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
bash scripts/native.sh
(cd build-native && zip -q -r ../base.apk lib -i "*.so")
zipalign -f -P 16 4 base.apk aligned.apk
apksigner verify --verbose releases/Drayven.apk
zipalign -c -P 16 4 releases/Drayven.apk
python - <<'PY'
from zipfile import ZipFile
with ZipFile('aligned.apk') as build, ZipFile('releases/Drayven.apk') as release:
    for name in build.namelist():
        if build.read(name) != release.read(name):
            raise SystemExit('Resource mismatch: '+name)
PY
