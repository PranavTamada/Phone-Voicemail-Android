# Shrinks the Wireless debugging client for Iris Device. See docs/third-party.md for its sources and licences.
# Names stay as they are, so a crash report and a licence check still say what is inside.
-dontobfuscate
-dontwarn **
-keepattributes *Annotation*,InnerClasses,EnclosingMethod,Signature,Exceptions
# Only what LocalAdb calls or overrides. The methods that connect to whatever the network announces are left out.
-keep class io.github.muntashirakon.adb.AbsAdbConnectionManager {
    public <init>();
    protected abstract *** *(...);
    public void setApi(int);
    public void setTimeout(long, java.util.concurrent.TimeUnit);
    public void setThrowOnUnauthorised(boolean);
    public void setHostAddress(java.lang.String);
    public boolean connect(java.lang.String, int);
    public boolean pair(java.lang.String, int, java.lang.String);
    public void disconnect();
    public void close();
    public io.github.muntashirakon.adb.AdbStream openStream(java.lang.String);
}
-keep class io.github.muntashirakon.adb.AdbStream { public *; }
-keep class io.github.muntashirakon.adb.AdbInputStream { public *; }
-keep class io.github.muntashirakon.adb.AdbConnection { public *; }
-keep class io.github.muntashirakon.adb.AdbPairingRequiredException { *; }
-keep class io.github.muntashirakon.adb.AdbAuthenticationFailedException { *; }
# Native code looks these up by name.
-keep class io.github.muntashirakon.crypto.** { *; }
-keep class org.conscrypt.** { *; }
# Iris makes the client certificate with these.
-keep class org.bouncycastle.asn1.x509.V3TBSCertificateGenerator { public *; }
-keep class org.bouncycastle.asn1.x509.SubjectPublicKeyInfo { public *; }
-keep class org.bouncycastle.asn1.x509.AlgorithmIdentifier { public *; }
-keep class org.bouncycastle.asn1.x509.Time { public *; }
-keep class org.bouncycastle.asn1.x500.X500Name { public *; }
-keep class org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers { *; }
-keep class org.bouncycastle.asn1.ASN1Integer { public *; }
-keep class org.bouncycastle.asn1.ASN1GeneralizedTime { public *; }
-keep class org.bouncycastle.asn1.ASN1EncodableVector { public *; }
-keep class org.bouncycastle.asn1.DERSequence { public *; }
-keep class org.bouncycastle.asn1.DERBitString { public *; }
-keep class org.bouncycastle.asn1.DERNull { *; }
-keep class org.bouncycastle.asn1.ASN1Object { public *; }
-keep class org.bouncycastle.asn1.ASN1Encodable { *; }
# The library writes the phone's debugging identity to the log. Iris keeps nothing of that kind there.
-assumenosideeffects class android.util.Log { public static *** d(...); public static *** v(...); public static *** i(...); public static *** w(...); public static *** e(...); }
-assumenosideeffects class java.lang.Throwable { public void printStackTrace(); }
-assumenosideeffects class java.io.PrintStream { public void println(...); }
