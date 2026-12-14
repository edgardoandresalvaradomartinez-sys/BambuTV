#!/bin/bash
# Compila Bambu TV sin Gradle (Linux). Variables: SDK (carpeta con android.jar, aapt2_64, dx, uber.jar,
# kotlinc/, proguard-7.6.1/, paho/ = github eclipse/paho.mqtt.java tag v1.2.5), KS_PASS (ver CLAVE-LLAVE.txt).
set -euo pipefail
cd "$(dirname "$0")/.."; R=$(pwd); P=app/src/main; B=build-manual; S=${SDK:?}
rm -rf $B && mkdir -p $B/{paho,kt,gen,tpl,sh} && cd $B
PH=$S/paho/org.eclipse.paho.client.mqttv3/src/main
sed 's/\${project.version}/1.2.5/; s/\${build.level}/20200730/' $PH/java-templates/org/eclipse/paho/client/mqttv3/internal/ClientComms.java > tpl/ClientComms.java
javac -nowarn -source 8 -target 8 -bootclasspath $S/android.jar -d paho $(find $PH/java -name '*.java') tpl/ClientComms.java
sed 's#<manifest #<manifest package="cl.bambutv" #' $R/$P/AndroidManifest.xml > AndroidManifest.xml
$S/aapt2_64 compile --dir $R/$P/res -o res.zip
$S/aapt2_64 link -o base.apk -I $S/android.jar --manifest AndroidManifest.xml --min-sdk-version 21 --target-sdk-version 35 --version-code ${VCODE:-1} --version-name ${VNAME:-1.0} --java gen --auto-add-overlay res.zip
javac -nowarn -source 8 -target 8 -bootclasspath $S/android.jar -d kt $(find gen -name '*.java')
$S/kotlinc/bin/kotlinc -nowarn -jvm-target 1.8 -Xlambdas=class -Xsam-conversions=class -Xstring-concat=inline -no-reflect -classpath $S/android.jar:paho:kt -d kt $(find $R/$P/java -name '*.kt')
cat > pg.pro <<PG
-injars kt
-injars paho
-injars $S/kotlinc/lib/kotlin-stdlib.jar(!META-INF/versions/**,!module-info.class)
-outjars shrunk.jar
-libraryjars $S/android.jar
-dontobfuscate
-dontoptimize
-ignorewarnings
-keep class cl.bambutv.** { *; }
-keep class org.eclipse.paho.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
PG
java -jar $S/proguard-7.6.1/lib/proguard.jar @pg.pro >/dev/null
(cd sh && unzip -q ../shrunk.jar)
java -cp $S/dex-tools-v2.4/lib/dx-30.0.2.jar com.android.dx.command.Main --dex --min-sdk-version=21 --output=classes.dex sh
cp base.apk unsigned.apk && zip -q -j unsigned.apk classes.dex && (cd $PH/resources && zip -q -r $R/$B/unsigned.apk .)
python3 $R/herramientas/zipalign.py unsigned.apk aligned.apk
java -jar $S/uber.jar -a aligned.apk -o out --ks $R/bambutv-release.jks --ksAlias bambutv --ksPass "$KS_PASS" --ksKeyPass "$KS_PASS" --skipZipAlign --allowResign
cp out/*.apk $R/BambuTV.apk && echo "Listo: BambuTV.apk"
