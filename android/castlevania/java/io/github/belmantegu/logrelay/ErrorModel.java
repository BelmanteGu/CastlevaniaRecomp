package io.github.belmantegu.logrelay;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public final class ErrorModel {
    private static final Pattern STR = Pattern.compile("\"%s\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.){0,300})\"");
    public final String code;
    public final String message;
    public final String requestId;
    public final int retryAfterS;
    public final boolean retryable;
    public final int status;

    private ErrorModel(int i, String str, String str2, boolean z, int i2, String str3) {
        this.status = i;
        this.code = str;
        this.message = str2;
        this.retryable = z;
        this.retryAfterS = i2;
        this.requestId = str3;
    }

    public static ErrorModel parse(int i, String str) {
        if (str == null) {
            str = "";
        }
        String str2 = str(str, "code");
        if (str2 == null || !str2.matches("[a-z0-9_]{1,40}")) {
            return fallback(i, str);
        }
        String str3 = str(str, "message");
        String str4 = str(str, "request_id");
        Matcher matcher = Pattern.compile("\"retry_after_s\"\\s*:\\s*(\\d{1,9})").matcher(str);
        int parseInt = matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
        return new ErrorModel(i, str2, str3 == null ? str2 : str3, Pattern.compile("\"retryable\"\\s*:\\s*true").matcher(str).find(), parseInt, str4);
    }

    /* JADX WARN: Removed duplicated region for block: B:11:0x005a  */
    /* JADX WARN: Removed duplicated region for block: B:7:0x0057  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    static io.github.belmantegu.logrelay.ErrorModel fallback(int r11, java.lang.String r12) {
        /*
            r0 = 1
            if (r11 != 0) goto L8
            java.lang.String r1 = "no_connection"
        L5:
            r8 = r0
            r6 = r1
            goto L4f
        L8:
            r1 = 400(0x190, float:5.6E-43)
            java.lang.String r2 = "refused_no_reason"
            r3 = 0
            if (r11 != r1) goto L1d
            boolean r0 = r12.isEmpty()
            if (r0 == 0) goto L17
        L15:
            r1 = r2
            goto L1a
        L17:
            java.lang.String r0 = "bad_request"
        L19:
            r1 = r0
        L1a:
            r6 = r1
            r8 = r3
            goto L4f
        L1d:
            r1 = 401(0x191, float:5.62E-43)
            if (r11 == r1) goto L45
            r1 = 403(0x193, float:5.65E-43)
            if (r11 != r1) goto L26
            goto L45
        L26:
            r1 = 404(0x194, float:5.66E-43)
            if (r11 != r1) goto L2d
            java.lang.String r1 = "not_found"
            goto L1a
        L2d:
            r1 = 413(0x19d, float:5.79E-43)
            if (r11 != r1) goto L34
            java.lang.String r1 = "too_large"
            goto L1a
        L34:
            r1 = 429(0x1ad, float:6.01E-43)
            if (r11 != r1) goto L3b
            java.lang.String r1 = "rate_limited"
            goto L5
        L3b:
            r1 = 500(0x1f4, float:7.0E-43)
            if (r11 < r1) goto L42
            java.lang.String r1 = "server_error"
            goto L5
        L42:
            java.lang.String r1 = "unexpected_status"
            goto L1a
        L45:
            boolean r0 = r12.isEmpty()
            if (r0 == 0) goto L4c
            goto L15
        L4c:
            java.lang.String r0 = "forbidden"
            goto L19
        L4f:
            io.github.belmantegu.logrelay.ErrorModel r0 = new io.github.belmantegu.logrelay.ErrorModel
            boolean r12 = r12.isEmpty()
            if (r12 == 0) goto L5a
            java.lang.String r12 = " (empty body)"
            goto L5c
        L5a:
            java.lang.String r12 = ""
        L5c:
            java.lang.StringBuilder r1 = new java.lang.StringBuilder
            java.lang.String r2 = "HTTP "
            r1.<init>(r2)
            r1.append(r11)
            r1.append(r12)
            java.lang.String r7 = r1.toString()
            r9 = -1
            r10 = 0
            r4 = r0
            r5 = r11
            r4.<init>(r5, r6, r7, r8, r9, r10)
            return r0
        */
        throw new UnsupportedOperationException("Method not decompiled: io.github.belmantegu.logrelay.ErrorModel.fallback(int, java.lang.String):io.github.belmantegu.logrelay.ErrorModel");
    }

    private static String str(String str, String str2) {
        Matcher matcher = Pattern.compile(String.format(Locale.ROOT, STR.pattern(), str2)).matcher(str);
        if (matcher.find()) {
            return matcher.group(1).replace("\\\"", "\"").replace("\\\\", "\\").replace("\\n", " ");
        }
        return null;
    }

    public String userMessage(boolean z) {
        String str;
        StringBuilder sb;
        String str2;
        String str3;
        int i;
        StringBuilder sb2;
        String str4 = this.code;
        str4.hashCode();
        switch (str4) {
            case "server_error":
            case "storage_failed":
            case "internal":
                if (!z) {
                    str = "Temporary server error. Try again.";
                    break;
                } else {
                    str = "Erro temporario no servidor. Tente de novo.";
                    break;
                }
            case "bad_header":
            case "invalid_envelope":
            case "pow_invalid":
            case "bad_signature":
                if (z) {
                    String str5 = this.code;
                    sb = new StringBuilder("O servidor recusou o formato do pedido (");
                    sb.append(str5);
                    str2 = "). Atualize o app.";
                } else {
                    String str6 = this.code;
                    sb = new StringBuilder("The server refused the request format (");
                    sb.append(str6);
                    str2 = "). Update the app.";
                }
                sb.append(str2);
                str = sb.toString();
                break;
            case "rate_limited":
            case "daily_cap":
                if (!z) {
                    str = "Send limit reached. Try again later.";
                    break;
                } else {
                    str = "Limite de envios atingido. Tente mais tarde.";
                    break;
                }
            case "too_large":
                if (!z) {
                    str = "The report is too big for the server.";
                    break;
                } else {
                    str = "O relatorio e grande demais para o servidor.";
                    break;
                }
            case "no_connection":
                if (!z) {
                    str = "No connection to the server.";
                    break;
                } else {
                    str = "Sem conexao com o servidor.";
                    break;
                }
            case "refused_no_reason":
                if (z) {
                    str = "O servidor recusou o envio sem explicar (HTTP " + this.status + "). Pode ser um servidor antigo; avise o desenvolvedor.";
                    break;
                } else {
                    str = "The server refused the report without a reason (HTTP " + this.status + "). It may be an old server; tell the developer.";
                    break;
                }
            case "clock_skew":
                if (z) {
                    str = "O relogio do aparelho esta errado. Acerte data e hora e tente de novo.";
                    break;
                } else {
                    str = "The device clock is wrong. Fix the date and time and try again.";
                    break;
                }
            case "game_not_allowed":
                if (z) {
                    str = "O servidor ainda nao aceita este jogo. O dono do projeto precisa liberar o id do jogo.";
                    break;
                } else {
                    str = "The server does not accept this game yet. The project owner has to allow the game id.";
                    break;
                }
            case "unknown_key":
                if (z) {
                    str = "Este app esta desatualizado para o servidor (chave antiga). Atualize o app.";
                    break;
                } else {
                    str = "This app is out of date for the server (old key). Update the app.";
                    break;
                }
            default:
                if (z) {
                    str3 = this.code;
                    i = this.status;
                    sb2 = new StringBuilder("O servidor recusou o envio (");
                } else {
                    str3 = this.code;
                    i = this.status;
                    sb2 = new StringBuilder("The server refused the report (");
                }
                sb2.append(str3);
                sb2.append(", HTTP ");
                sb2.append(i);
                sb2.append(").");
                str = sb2.toString();
                break;
        }
        String str7 = this.requestId;
        if (str7 == null) {
            return str;
        }
        return str + " [" + str7 + "]";
    }

    public boolean shouldRetry() {
        return this.retryable;
    }
}
