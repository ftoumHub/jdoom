package dev.hellftoum.jdoom.wad;

import java.io.ByteArrayOutputStream;

/**
 * Conversion d'une musique MUS (format DMX de Doom, lumps D_*) en fichier MIDI standard, pour
 * la jouer avec {@code javax.sound.midi}. Reprend mus2mid.c de Chocolate Doom (le moteur
 * d'origine passait le MUS directement à la bibliothèque DMX) :
 * <ul>
 *   <li>MIDI de format 0, une piste, 70 divisions par noire à 500 000 µs : 140 tics par seconde,
 *       l'horloge du MUS ;</li>
 *   <li>le canal MUS 15 devient le canal 9 (percussions) ; les autres reçoivent les canaux MIDI
 *       libres dans l'ordre de leur premier emploi, en sautant le 9, avec un « toutes notes
 *       éteintes » au premier emploi ;</li>
 *   <li>une note sans volume reprend le dernier volume de son canal (127 au départ) ;</li>
 *   <li>contrôleurs MUS 0 à 9 : changement d'instrument, banque, modulation, volume, panoramique,
 *       expression, réverbération, chorus, pédale, sourdine ; événements système 10 à 14 :
 *       tous sons coupés, toutes notes éteintes, mono, poly, contrôleurs remis à zéro.</li>
 * </ul>
 * Les lumps de Freedoom sont déjà en MIDI ({@code MThd}) : {@link #toMidi} les laisse tels quels.
 */
public final class Mus {

    private static final int PERCUSSION_MUS = 15, PERCUSSION_MIDI = 9;
    /** Contrôleurs MUS → MIDI (indices 0 à 14 ; 0 est le changement d'instrument, traité à part). */
    private static final int[] CONTROLLER = {0x00, 0x00, 0x01, 0x07, 0x0A, 0x0B, 0x5B, 0x5D, 0x40, 0x43,
        0x78, 0x7B, 0x7E, 0x7F, 0x79};

    private Mus() { }

    public static boolean isMus(byte[] b) {
        return b.length >= 16 && b[0] == 'M' && b[1] == 'U' && b[2] == 'S' && b[3] == 0x1A;
    }

    /** Un MUS converti en MIDI ; tout autre contenu (MIDI déjà) est rendu inchangé. */
    public static byte[] toMidi(byte[] lump) {
        return isMus(lump) ? new Converter(lump).run() : lump;
    }

    private static final class Converter {
        private final byte[] in;
        private int pos;
        private final ByteArrayOutputStream track = new ByteArrayOutputStream();
        private long queuedTime;
        private final int[] channelMap = new int[16];
        private final int[] velocity = new int[16];

        Converter(byte[] in) {
            this.in = in;
            java.util.Arrays.fill(channelMap, -1);
            java.util.Arrays.fill(velocity, 127);
        }

        private int u16(int at) {
            return (in[at] & 0xFF) | (in[at + 1] & 0xFF) << 8;
        }

        /** Octet suivant de la partition, -1 à la fin du lump. */
        private int next() {
            return pos < in.length ? in[pos++] & 0xFF : -1;
        }

        byte[] run() {
            pos = u16(6);                                    // scoreStart
            // tempo : 500 000 µs par noire
            track.write(0x00);
            track.writeBytes(new byte[]{(byte) 0xFF, 0x51, 0x03, 0x07, (byte) 0xA1, 0x20});
            loop:
            while (true) {
                int desc = next();
                if (desc < 0) break;
                int ch = midiChannel(desc & 0x0F);
                switch ((desc >> 4) & 7) {
                    case 0 -> {                              // relâcher une note
                        int key = next();
                        if (key < 0) break loop;
                        event(0x80 | ch, key & 0x7F, 0);
                    }
                    case 1 -> {                              // jouer une note
                        int key = next();
                        if (key < 0) break loop;
                        if ((key & 0x80) != 0) {
                            int v = next();
                            if (v < 0) break loop;
                            velocity[desc & 0x0F] = v & 0x7F;
                        }
                        event(0x90 | ch, key & 0x7F, velocity[desc & 0x0F]);
                    }
                    case 2 -> {                              // molette de hauteur, 8 bits → 14 bits
                        int b = next();
                        if (b < 0) break loop;
                        int bend = b * 64;
                        event(0xE0 | ch, bend & 0x7F, (bend >> 7) & 0x7F);
                    }
                    case 3 -> {                              // événement système, sans valeur
                        int c = next();
                        if (c < 10 || c > 14) break loop;
                        event(0xB0 | ch, CONTROLLER[c], 0);
                    }
                    case 4 -> {                              // contrôleur
                        int c = next(), v = next();
                        if (v < 0 || c > 9) break loop;
                        v = Math.min(v, 0x7F);
                        if (c == 0) {
                            writeTime();
                            track.write(0xC0 | ch);
                            track.write(v);
                        } else {
                            event(0xB0 | ch, CONTROLLER[c], v);
                        }
                    }
                    case 5 -> { }                            // fin de mesure
                    case 6 -> { break loop; }                // fin de la partition
                    default -> { break loop; }               // type 7 : inconnu
                }
                if ((desc & 0x80) != 0) {                    // délai avant l'événement suivant
                    long delay = 0;
                    int b;
                    do {
                        b = next();
                        if (b < 0) break loop;
                        delay = delay * 128 + (b & 0x7F);
                    } while ((b & 0x80) != 0);
                    queuedTime += delay;
                }
            }
            writeTime();
            track.writeBytes(new byte[]{(byte) 0xFF, 0x2F, 0x00});

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.writeBytes(new byte[]{'M', 'T', 'h', 'd', 0, 0, 0, 6, 0, 0, 0, 1, 0, 70, 'M', 'T', 'r', 'k'});
            int len = track.size();
            out.writeBytes(new byte[]{(byte) (len >>> 24), (byte) (len >>> 16), (byte) (len >>> 8), (byte) len});
            out.writeBytes(track.toByteArray());
            return out.toByteArray();
        }

        private int midiChannel(int musChannel) {
            if (musChannel == PERCUSSION_MUS) return PERCUSSION_MIDI;
            if (channelMap[musChannel] < 0) {
                int max = -1;
                for (int c : channelMap) max = Math.max(max, c);
                int ch = max + 1;
                if (ch == PERCUSSION_MIDI) ch++;
                channelMap[musChannel] = ch;
                event(0xB0 | ch, 0x7B, 0);                   // toutes notes éteintes au premier emploi
            }
            return channelMap[musChannel];
        }

        private void event(int status, int a, int b) {
            writeTime();
            track.write(status);
            track.write(a);
            track.write(b);
        }

        /** Le délai accumulé, en quantité de longueur variable du MIDI. */
        private void writeTime() {
            long t = queuedTime;
            long buffer = t & 0x7F;
            while ((t >>= 7) != 0) {
                buffer <<= 8;
                buffer |= (t & 0x7F) | 0x80;
            }
            while (true) {
                track.write((int) (buffer & 0xFF));
                if ((buffer & 0x80) != 0) buffer >>>= 8;
                else break;
            }
            queuedTime = 0;
        }
    }
}
