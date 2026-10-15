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
    static ErrorModel fallback(int i, String str) {
        String code;
        boolean retry = false;
        if (i == 0) {
            code = "no_connection";
            retry = true;
        } else if (i == 400) {
            code = str.isEmpty() ? "refused_no_reason" : "bad_request";
        } else if (i == 401 || i == 403) {
            code = str.isEmpty() ? "refused_no_reason" : "forbidden";
        } else if (i == 404) {
            code = "not_found";
        } else if (i == 413) {
            code = "too_large";
        } else if (i == 429) {
            code = "rate_limited";
            retry = true;
        } else if (i >= 500) {
            code = "server_error";
            retry = true;
        } else {
            code = "unexpected_status";
        }
        return new ErrorModel(i, code, "HTTP " + i + (str.isEmpty() ? " (empty body)" : ""), retry, -1, null);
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
