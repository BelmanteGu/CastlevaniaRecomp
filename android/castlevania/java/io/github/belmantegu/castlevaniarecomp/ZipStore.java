package io.github.belmantegu.castlevaniarecomp;

import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes.dex */
public final class ZipStore implements Closeable {
    private static final long MAX_CENTRAL_DIR = 268435456;
    private static final int SIG_CEN = 33639248;
    private static final int SIG_EOCD = 101010256;
    private static final int SIG_EOCD64 = 101075792;
    private static final int SIG_LOC64 = 117853008;
    private static final int SIG_LOCAL = 67324752;
    private final FileChannel ch;
    private final List<Entry> entries = new ArrayList();
    private final long length;

    public static final class Entry {
        public long crc;
        public int flags;
        long localOffset;
        public int method;
        public String name;
        public long size;
        public long storedSize;

        public boolean isDirectory() {
            return this.name.endsWith("/");
        }
    }

    public ZipStore(FileChannel fileChannel) throws IOException {
        this.ch = fileChannel;
        this.length = fileChannel.size();
        readDirectory();
    }

    public List<Entry> entries() {
        return this.entries;
    }

    public long archiveLength() {
        return this.length;
    }

    private ByteBuffer readAt(long j, int i) throws IOException {
        if (j < 0 || i + j > this.length) {
            throw new IOException("Arquivo ZIP truncado ou invalido (leitura fora do arquivo, posicao " + j + ")");
        }
        ByteBuffer order = ByteBuffer.allocate(i).order(ByteOrder.LITTLE_ENDIAN);
        while (order.hasRemaining()) {
            if (this.ch.read(order, order.position() + j) < 0) {
                throw new IOException("Arquivo ZIP truncado (fim inesperado)");
            }
        }
        order.flip();
        return order;
    }

    private void readDirectory() throws IOException {
        int s;
        int i;
        long j;
        int i2;
        int i3;
        long j2 = this.length;
        if (j2 < 22) {
            throw new IOException("Nao e um arquivo ZIP (muito pequeno)");
        }
        int min = (int) Math.min(j2, 65557L);
        long j3 = min;
        ByteBuffer readAt = readAt(this.length - j3, min);
        int i4 = min - 22;
        while (true) {
            s = 65535;
            if (i4 < 0) {
                i4 = -1;
                break;
            } else if (readAt.getInt(i4) == SIG_EOCD && i4 + 22 + (readAt.getShort(i4 + 20) & 65535) == min) {
                break;
            } else {
                i4--;
            }
        }
        if (i4 < 0) {
            throw new IOException("ZIP truncado ou invalido: fim do diretorio central nao encontrado");
        }
        long j4 = (this.length - j3) + i4;
        long j5 = readAt.getShort(i4 + 10) & 65535;
        long j6 = 4294967295L;
        long j7 = readAt.getInt(i4 + 12) & 4294967295L;
        long j8 = readAt.getInt(i4 + 16) & 4294967295L;
        boolean z = false;
        boolean z2 = j5 == 65535 || j7 == 4294967295L || j8 == 4294967295L;
        if (j4 >= 20) {
            ByteBuffer readAt2 = readAt(j4 - 20, 20);
            if (readAt2.getInt(0) == SIG_LOC64) {
                ByteBuffer readAt3 = readAt(readAt2.getLong(8), 56);
                if (readAt3.getInt(0) != SIG_EOCD64) {
                    throw new IOException("ZIP64: registro do diretorio central invalido");
                }
                j5 = readAt3.getLong(32);
                j7 = readAt3.getLong(40);
                j8 = readAt3.getLong(48);
                z = true;
            }
        }
        if (z2 && !z) {
            throw new IOException("ZIP64: localizador do diretorio central ausente");
        }
        if (j7 < 0 || j7 > MAX_CENTRAL_DIR || j8 < 0 || j8 + j7 > this.length) {
            throw new IOException("ZIP truncado ou invalido: diretorio central fora do arquivo");
        }
        ByteBuffer readAt4 = readAt(j8, (int) j7);
        long j9 = 0;
        while (j9 < j5) {
            int position = readAt4.position();
            if (readAt4.remaining() < 46 || readAt4.getInt(position) != SIG_CEN) {
                throw new IOException("Diretorio central corrompido na entrada " + j9);
            }
            Entry entry = new Entry();
            entry.flags = readAt4.getShort(position + 8) & s;
            entry.method = readAt4.getShort(position + 10) & s;
            entry.crc = readAt4.getInt(position + 16) & j6;
            entry.storedSize = readAt4.getInt(position + 20) & j6;
            entry.size = readAt4.getInt(position + 24) & j6;
            int i5 = readAt4.getShort(position + 28) & s;
            int i6 = readAt4.getShort(position + 30) & s;
            int i7 = readAt4.getShort(position + 32) & s;
            long j10 = j9;
            entry.localOffset = readAt4.getInt(position + 42) & j6;
            int i8 = position + 46;
            int i9 = i8 + i5;
            int i10 = i6 + i9;
            int i11 = i7 + i10;
            if (i11 > readAt4.limit()) {
                throw new IOException("Diretorio central corrompido na entrada " + j10);
            }
            byte[] bArr = new byte[i5];
            readAt4.position(i8);
            readAt4.get(bArr);
            entry.name = new String(bArr, StandardCharsets.UTF_8);
            while (true) {
                int i12 = i9 + 4;
                if (i12 <= i10) {
                    int i13 = readAt4.getShort(i9) & 65535;
                    int i14 = readAt4.getShort(i9 + 2) & 65535;
                    if (i12 + i14 > i10) {
                        break;
                    }
                    if (i13 == 1) {
                        i = i14;
                        if (entry.size == j6 && (i3 = i9 + 12) <= i10) {
                            entry.size = readAt4.getLong(i12);
                            i12 = i3;
                        }
                        if (entry.storedSize == 4294967295L && (i2 = i12 + 8) <= i10) {
                            entry.storedSize = readAt4.getLong(i12);
                            i12 = i2;
                        }
                        j = 4294967295L;
                        if (entry.localOffset == 4294967295L && i12 + 8 <= i10) {
                            entry.localOffset = readAt4.getLong(i12);
                        }
                    } else {
                        i = i14;
                        j = j6;
                    }
                    i9 += i + 4;
                    j6 = j;
                }
            }
            readAt4.position(i11);
            this.entries.add(entry);
            j9 = j10 + 1;
            j6 = j6;
            s = 65535;
        }
    }

    public long dataStart(Entry entry) throws IOException {
        if ((entry.flags & 1) != 0) {
            throw new IOException("Entrada criptografada nao suportada: " + entry.name);
        }
        if (entry.method != 0) {
            throw new IOException("Metodo de compressao " + entry.method + " nao suportado (so STORED): " + entry.name);
        }
        if (entry.size != entry.storedSize) {
            throw new IOException("Tamanhos inconsistentes: " + entry.name);
        }
        ByteBuffer r0 = readAt(entry.localOffset, 30);
        if (r0.getInt(0) != SIG_LOCAL) {
            throw new IOException("Cabecalho local invalido: " + entry.name);
        }
        long j = entry.localOffset + 30 + (r0.getShort(26) & 65535) + (r0.getShort(28) & 65535);
        if (entry.storedSize + j <= this.length) {
            return j;
        }
        throw new IOException("ZIP truncado: dados de " + entry.name + " passam do fim do arquivo");
    }

    public int read(long j, Entry entry, long j2, ByteBuffer byteBuffer) throws IOException {
        long j3 = entry.size - j2;
        if (j3 <= 0) {
            return -1;
        }
        if (byteBuffer.remaining() > j3) {
            byteBuffer.limit((int) (byteBuffer.position() + j3));
        }
        int read = this.ch.read(byteBuffer, j + j2);
        if (read >= 0) {
            return read;
        }
        throw new IOException("ZIP truncado durante a leitura de " + entry.name);
    }

    @Override // java.io.Closeable, java.lang.AutoCloseable
    public void close() throws IOException {
        this.ch.close();
    }
}
