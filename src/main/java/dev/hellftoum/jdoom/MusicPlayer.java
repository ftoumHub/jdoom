package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.wad.Mus;
import dev.hellftoum.jdoom.wad.Wad;

import javax.sound.midi.InvalidMidiDataException;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Receiver;
import javax.sound.midi.Sequence;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Soundbank;
import javax.sound.midi.Synthesizer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Les musiques {@code D_*} du WAD jouées par {@code javax.sound.midi} (i_sdlmusic.c de Chocolate
 * Doom) : MUS converti en MIDI ({@link Mus}), séquenceur Java, synthétiseur logiciel du JDK
 * (Gervill) avec ses instruments par défaut, ou une banque SoundFont {@code .sf2} donnée.
 * <p>
 * Le volume suit I_SetMusicVolume : le volume de chaque canal (contrôleur 7) demandé par le
 * morceau est multiplié par {@code snd_MusicVolume × 8 / 127}, et renvoyé à chaque changement du
 * réglage ({@link VolumeReceiver}).
 * <p>
 * Ouvrir le synthétiseur prend du temps (chargement des instruments) : tout se fait sur un fil à
 * part, dans l'ordre des demandes, sans jamais bloquer la boucle du jeu. Sans sortie audio, la
 * musique se coupe pour la partie en disant pourquoi, une seule fois.
 */
public final class MusicPlayer implements Music {

    private final Wad wad;
    private final Path soundFont;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "musique");
        t.setDaemon(true);
        return t;
    });

    // côté jeu : ce qui a été demandé, pour ne transmettre que les changements
    private String current;
    private volatile boolean paused;
    private volatile int volume = -1;

    // côté fil de la musique
    private Sequencer sequencer;
    private Synthesizer synth;
    private VolumeReceiver out;
    private volatile boolean enabled = true;

    /** @param soundFont banque d'instruments {@code .sf2}, ou {@code null} pour celle du JDK */
    public MusicPlayer(Wad wad, Path soundFont) {
        this.wad = wad;
        this.soundFont = soundFont;
    }

    @Override
    public void change(String lump, boolean loop) {
        if (lump == null || lump.equals(current) || !enabled) return;
        current = lump;
        byte[] data = wad.lump(lump).map(MusicPlayer::bytes).orElse(null);
        worker.execute(() -> play(lump, data, loop));
    }

    @Override
    public void pause(boolean p) {
        if (p == paused || !enabled) return;
        paused = p;
        worker.execute(() -> {
            if (sequencer == null || sequencer.getSequence() == null) return;
            if (p) {
                sequencer.stop();
                out.allNotesOff();
            } else {
                sequencer.start();
            }
        });
    }

    @Override
    public void setVolume(int v) {
        int vol = Math.clamp(v, 0, 15);
        if (vol == volume || !enabled) return;
        volume = vol;
        worker.execute(() -> {
            if (out != null) out.setVolume(vol);
        });
    }

    private static byte[] bytes(ByteBuffer b) {
        byte[] a = new byte[b.remaining()];
        b.duplicate().get(a);
        return a;
    }

    /** Sur le fil de la musique : ouvre la sortie au premier morceau, puis le joue depuis le début. */
    private void play(String lump, byte[] data, boolean loop) {
        if (!enabled) return;
        try {
            if (sequencer == null) open();
            sequencer.stop();
            out.reset();
            if (data == null) return;                       // morceau absent : silence
            Sequence seq = MidiSystem.getSequence(new ByteArrayInputStream(Mus.toMidi(data)));
            sequencer.setSequence(seq);
            sequencer.setTickPosition(0);
            sequencer.setLoopCount(loop ? Sequencer.LOOP_CONTINUOUSLY : 0);
            if (!paused) sequencer.start();
        } catch (InvalidMidiDataException | IOException e) {
            System.err.println("Musique " + lump + " illisible : " + e.getMessage());
        } catch (Exception | LinkageError e) {
            disable(e);
        }
    }

    private void open() throws Exception {
        synth = MidiSystem.getSynthesizer();
        synth.open();
        if (soundFont != null && Files.isRegularFile(soundFont)) {
            try {
                Soundbank bank = MidiSystem.getSoundbank(soundFont.toFile());
                if (synth.isSoundbankSupported(bank)) {
                    synth.unloadAllInstruments(synth.getDefaultSoundbank());
                    synth.loadAllInstruments(bank);
                }
            } catch (InvalidMidiDataException | IOException e) {
                System.err.println("Banque " + soundFont + " illisible, instruments du JDK : " + e.getMessage());
            }
        }
        out = new VolumeReceiver(synth.getReceiver());
        out.setVolume(Math.max(volume, 0));
        sequencer = MidiSystem.getSequencer(false);
        sequencer.open();
        sequencer.getTransmitter().setReceiver(out);
    }

    private void disable(Throwable e) {
        if (enabled) System.err.println("Musique désactivée : " + e);
        enabled = false;
        try {
            if (sequencer != null) sequencer.close();
            if (synth != null) synth.close();
        } catch (RuntimeException ignored) {
            // déjà hors service
        }
    }

    /**
     * Entre le séquenceur et le synthétiseur : applique le volume de la musique au volume de
     * chaque canal (contrôleur 7), en gardant celui que le morceau demande pour le réappliquer.
     */
    static final class VolumeReceiver implements Receiver {
        private static final int DEFAULT_CHANNEL_VOLUME = 100;   // valeur du MIDI général
        private final Receiver target;
        private final int[] channelVolume = new int[16];
        private int musicVolume = 8;

        VolumeReceiver(Receiver target) {
            this.target = target;
            java.util.Arrays.fill(channelVolume, DEFAULT_CHANNEL_VOLUME);
        }

        /** Volume réellement envoyé pour un volume de canal donné. */
        int scaled(int channelVol) {
            return channelVol * musicVolume * 8 / 127;
        }

        synchronized void setVolume(int v) {
            musicVolume = Math.clamp(v, 0, 15);
            for (int ch = 0; ch < 16; ch++) control(ch, 7, scaled(channelVolume[ch]));
        }

        /** Nouveau morceau : notes éteintes, contrôleurs et volumes des canaux remis à zéro. */
        synchronized void reset() {
            for (int ch = 0; ch < 16; ch++) {
                control(ch, 123, 0);
                control(ch, 121, 0);
                channelVolume[ch] = DEFAULT_CHANNEL_VOLUME;
                control(ch, 7, scaled(DEFAULT_CHANNEL_VOLUME));
            }
        }

        void allNotesOff() {
            for (int ch = 0; ch < 16; ch++) control(ch, 123, 0);
        }

        private void control(int ch, int controller, int value) {
            try {
                target.send(new ShortMessage(ShortMessage.CONTROL_CHANGE, ch, controller, value), -1);
            } catch (InvalidMidiDataException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public synchronized void send(MidiMessage message, long timeStamp) {
            if (message instanceof ShortMessage m && m.getCommand() == ShortMessage.CONTROL_CHANGE
                && m.getData1() == 7) {
                channelVolume[m.getChannel()] = m.getData2();
                control(m.getChannel(), 7, scaled(m.getData2()));
                return;
            }
            target.send(message, timeStamp);
        }

        @Override
        public void close() {
            target.close();
        }
    }
}
