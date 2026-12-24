package app.iris;

import android.content.Context;
import app.iris.core.security.Sealed;
import app.iris.data.DeviceKey;
import java.io.*;
import java.math.BigInteger;
import java.security.*;
import java.security.cert.*;
import java.security.cert.Certificate;
import java.security.spec.*;
import java.util.Date;
import org.bouncycastle.asn1.*;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.*;

/**
 * The identity that this phone's Wireless debugging knows Iris by. It is encrypted with a key that never leaves
 * Android's Keystore, stays out of every backup and is never shown or logged.
 */
final class AdbKey {
    private static final String PURPOSE="iris.debugging.v1",ALIAS="iris.local.debugging.v1";
    final PrivateKey secret;
    final Certificate certificate;
    private AdbKey(PrivateKey secret,Certificate certificate){this.secret=secret;this.certificate=certificate;}
    static File file(Context c){return new File(c.getNoBackupFilesDir(),"debugging.key");}
    /** The library remembers the first key it used for as long as this process lives. */
    private static AdbKey used;
    static synchronized AdbKey get(Context c)throws Exception{
        if(used!=null)return used;
        File file=file(c);
        if(file.exists())try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            byte[] pkcs=Sealed.read(in,DeviceKey.get(ALIAS,true),PURPOSE,8192),der=Sealed.read(in,DeviceKey.get(ALIAS,true),PURPOSE,8192);
            used=new AdbKey(KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pkcs)),certificate(der));
            java.util.Arrays.fill(pkcs,(byte)0);
            return used;
        }catch(Exception damaged){Phones.paired(c,false);/* A new key needs a new pairing. */}
        KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair=generator.generateKeyPair();
        byte[] der=sign(pair),pkcs=pair.getPrivate().getEncoded();
        File fresh=new File(file.getPath()+".new");
        try(FileOutputStream raw=new FileOutputStream(fresh);DataOutputStream out=new DataOutputStream(raw)){
            Sealed.write(out,DeviceKey.get(ALIAS,false),PURPOSE,pkcs);Sealed.write(out,DeviceKey.get(ALIAS,false),PURPOSE,der);
            out.flush();raw.getFD().sync();
        }finally{java.util.Arrays.fill(pkcs,(byte)0);}
        if(!fresh.renameTo(file))throw new IOException();
        return used=new AdbKey(pair.getPrivate(),certificate(der));
    }
    private static Certificate certificate(byte[] der)throws CertificateException{
        return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
    }
    /** Wireless debugging identifies a client by the key in a self-signed certificate. The names mean nothing. */
    static byte[] sign(KeyPair pair)throws Exception{
        AlgorithmIdentifier method=new AlgorithmIdentifier(PKCSObjectIdentifiers.sha256WithRSAEncryption,DERNull.INSTANCE);
        V3TBSCertificateGenerator body=new V3TBSCertificateGenerator();
        X500Name name=new X500Name("CN=Iris");
        body.setSerialNumber(new ASN1Integer(BigInteger.ONE));body.setIssuer(name);body.setSubject(name);
        body.setStartDate(new Time(new ASN1GeneralizedTime(new Date(1700000000000L))));
        body.setEndDate(new Time(new ASN1GeneralizedTime(new Date(4000000000000L))));
        body.setSignature(method);
        body.setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(pair.getPublic().getEncoded()));
        ASN1Object content=body.generateTBSCertificate();
        Signature signer=Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());signer.update(content.getEncoded("DER"));
        ASN1EncodableVector whole=new ASN1EncodableVector();
        whole.add(content);whole.add(method);whole.add(new DERBitString(signer.sign()));
        return new DERSequence(whole).getEncoded("DER");
    }
}
