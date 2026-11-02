package io.github.belmantegu.dsold.core;

/* loaded from: classes.dex */
public final class LinksException extends Exception {
    public static final String BAD_FORMAT = "bad_format";
    public static final String BAD_IMAGE_REF = "bad_image_ref";
    public static final String BAD_JSON = "bad_json";
    public static final String BAD_SIGNATURE = "bad_signature";
    public static final String BAD_URL = "bad_url";
    public static final String EXPIRED = "expired";
    public static final String IMAGE_DIMENSIONS = "image_dimensions";
    public static final String IMAGE_HASH = "image_hash";
    public static final String IMAGE_SIZE = "image_size";
    public static final String IMAGE_TYPE = "image_type";
    public static final String NOT_YET_VALID = "not_yet_valid";
    public static final String ROLLBACK = "rollback";
    public static final String TOO_LARGE = "too_large";
    public static final String TOO_MANY = "too_many_links";
    public static final String UNKNOWN_KEY = "unknown_key";
    public static final String UNKNOWN_KEY_ID = "unknown_key_id";
    public static final String WRONG_APP = "wrong_app";
    public final String reason;

    public LinksException(String str, String str2) {
        super(str + ": " + str2);
        this.reason = str;
    }
}
