set -eu
B=${BUILD_TOOLS:-/tmp/sdk/android-15}
J=${ANDROID_JAR:-/tmp/sdk/android-35/android.jar}
mkdir -p out
"$B/aapt" package -f -M AndroidManifest.xml -S res -I "$J" -F base.apk
java -jar "${ECJ:-/tmp/sdk/ecj-3.38.0.jar}" -1.8 -nowarn -cp "$J" -d out *.java
"$B/d8" --min-api 26 --lib "$J" out/app/price/bell/*.class
zip -q base.apk classes.dex
"$B/zipalign" -f 4 base.apk aligned.apk
"$B/apksigner" sign --ks "${KEY:-/tmp/price.jks}" --ks-pass file:"${PASSFILE:-/tmp/pass}" --out PriceBell.apk aligned.apk
"$B/apksigner" verify --verbose PriceBell.apk
