-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# The release gate and independent verifier identify the published operation ABI.
-keep,includedescriptorclasses class be.sigmadelta.solwallet.mirage.OfflineOperations {
    public static java.util.Map readGroup(java.lang.String);
    public static be.sigmadelta.solwallet.mirage.OfflineOperations$JsonPost prepareJsonPost(java.lang.String);
    public static byte[] signProof(java.lang.String, byte[]);
}
