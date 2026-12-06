package dev.hellftoum.jdoom;

import org.junit.jupiter.api.Test;

import javax.sound.midi.MidiMessage;
import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Jalon 0.10 : le volume de la musique appliqué au volume des canaux (I_SetMusicVolume). */
class MusicPlayerTest {

    private final List<ShortMessage> sent = new ArrayList<>();
    private final Receiver synth = new Receiver() {
        @Override public void send(MidiMessage m, long t) { sent.add((ShortMessage) m); }
        @Override public void close() { }
    };

    private int lastVolume(int channel) {
        for (int i = sent.size() - 1; i >= 0; i--) {
            ShortMessage m = sent.get(i);
            if (m.getCommand() == ShortMessage.CONTROL_CHANGE && m.getData1() == 7 && m.getChannel() == channel) {
                return m.getData2();
            }
        }
        return -1;
    }

    @Test
    void le_volume_du_morceau_est_multiplie_par_le_reglage() throws Exception {
        var r = new MusicPlayer.VolumeReceiver(synth);
        r.setVolume(15);
        assertEquals(100 * 120 / 127, lastVolume(3), "volume par défaut du canal, au maximum du réglage");
        r.send(new ShortMessage(ShortMessage.CONTROL_CHANGE, 3, 7, 127), -1);
        assertEquals(120, lastVolume(3));
        r.setVolume(8);
        assertEquals(127 * 64 / 127, lastVolume(3), "le volume demandé par le morceau est gardé et réappliqué");
        r.setVolume(0);
        assertEquals(0, lastVolume(3));
        assertEquals(0, lastVolume(9));
    }

    @Test
    void les_autres_messages_passent_tels_quels() throws Exception {
        var r = new MusicPlayer.VolumeReceiver(synth);
        ShortMessage note = new ShortMessage(ShortMessage.NOTE_ON, 2, 60, 100);
        r.send(note, 5);
        assertSame(note, sent.getLast());
    }

    @Test
    void un_nouveau_morceau_remet_les_canaux_a_zero() throws Exception {
        var r = new MusicPlayer.VolumeReceiver(synth);
        r.setVolume(15);
        r.send(new ShortMessage(ShortMessage.CONTROL_CHANGE, 0, 7, 20), -1);
        r.reset();
        assertEquals(100 * 120 / 127, lastVolume(0));
        assertTrue(sent.stream().anyMatch(m -> m.getData1() == 123 && m.getChannel() == 15), "notes éteintes");
    }
}
