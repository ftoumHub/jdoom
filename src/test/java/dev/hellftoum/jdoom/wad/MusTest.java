package dev.hellftoum.jdoom.wad;

import org.junit.jupiter.api.Test;

import javax.sound.midi.MetaMessage;
import javax.sound.midi.MidiEvent;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Track;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Jalon 0.10 : MUS → MIDI (mus2mid.c) et lecture des musiques de Freedoom. */
class MusTest {

    /** Un MUS minimal : en-tête de 16 octets, puis la partition. */
    private static byte[] mus(int... score) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.writeBytes(new byte[]{'M', 'U', 'S', 0x1A});
        int[] header = {score.length, 16, 1, 0, 0, 0};
        for (int h : header) {
            b.write(h & 0xFF);
            b.write(h >> 8);
        }
        for (int s : score) b.write(s);
        return b.toByteArray();
    }

    private record Ev(long tick, int command, int channel, int a, int b) { }

    private static List<Ev> events(Sequence seq) {
        List<Ev> out = new ArrayList<>();
        for (Track t : seq.getTracks()) {
            for (int i = 0; i < t.size(); i++) {
                MidiEvent e = t.get(i);
                if (e.getMessage() instanceof ShortMessage m) {
                    out.add(new Ev(e.getTick(), m.getCommand(), m.getChannel(), m.getData1(), m.getData2()));
                }
            }
        }
        return out;
    }

    private static Sequence convert(byte[] mus) throws Exception {
        return MidiSystem.getSequence(new ByteArrayInputStream(Mus.toMidi(mus)));
    }

    @Test
    void notes_instrument_delais_et_molette() throws Exception {
        Sequence seq = convert(mus(
            0x40, 0, 30,                 // canal 0 : instrument 30
            0x90, 0x80 | 60, 100, 70,    // note 60 au volume 100, puis 70 tics
            0x00, 60,                    // relâchée
            0x90, 62, 0x81, 0x0C,        // note 62 sans volume : reprend 100 ; délai 140 sur deux octets
            0x2F, 0x80,                  // percussions (canal MUS 15) : molette au centre
            0x1F, 36,                    // grosse caisse, volume initial 127
            0x60));                      // fin
        assertEquals(Sequence.PPQ, seq.getDivisionType());
        assertEquals(70, seq.getResolution(), "70 divisions par noire");
        MetaMessage tempo = (MetaMessage) seq.getTracks()[0].get(0).getMessage();
        assertEquals(0x51, tempo.getType());
        byte[] t = tempo.getData();
        assertEquals(500_000, (t[0] & 0xFF) << 16 | (t[1] & 0xFF) << 8 | (t[2] & 0xFF), "140 tics par seconde");

        List<Ev> ev = events(seq);
        assertEquals(new Ev(0, ShortMessage.CONTROL_CHANGE, 0, 0x7B, 0), ev.get(0), "notes éteintes au premier emploi");
        assertEquals(new Ev(0, ShortMessage.PROGRAM_CHANGE, 0, 30, 0), ev.get(1));
        assertEquals(new Ev(0, ShortMessage.NOTE_ON, 0, 60, 100), ev.get(2));
        assertEquals(new Ev(70, ShortMessage.NOTE_OFF, 0, 60, 0), ev.get(3));
        assertEquals(new Ev(70, ShortMessage.NOTE_ON, 0, 62, 100), ev.get(4));
        assertEquals(new Ev(70 + 140, ShortMessage.PITCH_BEND, 9, 0, 64), ev.get(5), "canal MUS 15 → percussions MIDI");
        assertEquals(new Ev(210, ShortMessage.NOTE_ON, 9, 36, 127), ev.get(6));
        assertEquals(7, ev.size());
    }

    @Test
    void les_canaux_sont_attribues_dans_l_ordre_en_sautant_les_percussions() throws Exception {
        int[] score = new int[11 * 2 + 1];
        int n = 0;
        for (int ch : new int[]{3, 0, 1, 2, 4, 5, 6, 7, 8, 9, 10}) {
            score[n++] = 0x10 | ch;
            score[n++] = 60;
        }
        score[n] = 0x60;
        List<Integer> channels = events(convert(mus(score))).stream()
            .filter(e -> e.command() == ShortMessage.NOTE_ON).map(Ev::channel).toList();
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 10, 11), channels);
    }

    @Test
    void controleurs_et_evenements_systeme() throws Exception {
        List<Ev> ev = events(convert(mus(
            0x40, 3, 90,                 // volume
            0x40, 4, 200,                // panoramique, borné à 127
            0x40, 8, 127,                // pédale
            0x30, 11,                    // toutes notes éteintes
            0x30, 14,                    // contrôleurs remis à zéro
            0x60)));
        assertEquals(List.of(
            new Ev(0, ShortMessage.CONTROL_CHANGE, 0, 0x7B, 0),
            new Ev(0, ShortMessage.CONTROL_CHANGE, 0, 7, 90),
            new Ev(0, ShortMessage.CONTROL_CHANGE, 0, 10, 127),
            new Ev(0, ShortMessage.CONTROL_CHANGE, 0, 64, 127),
            new Ev(0, ShortMessage.CONTROL_CHANGE, 0, 123, 0),
            new Ev(0, ShortMessage.CONTROL_CHANGE, 0, 121, 0)), ev);
    }

    @Test
    void un_mus_tronque_donne_quand_meme_un_midi_valide() throws Exception {
        byte[] m = mus(0x90, 0x80 | 60, 100, 0x83);     // délai interrompu par la fin du lump
        Sequence seq = convert(m);
        assertEquals(1, events(seq).stream().filter(e -> e.command() == ShortMessage.NOTE_ON).count());
    }

    @Test
    void un_midi_reste_tel_quel() {
        byte[] midi = {'M', 'T', 'h', 'd', 0, 0, 0, 6};
        assertSame(midi, Mus.toMidi(midi));
        assertFalse(Mus.isMus(midi));
    }

    @Test
    void toutes_les_musiques_de_freedoom_se_lisent() throws Exception {
        Optional<Path> p = WadLocator.find(null);
        assumeTrue(p.isPresent(), "freedoom1.wad absent");
        Wad wad = Wad.open(p.get());
        List<String> names = new ArrayList<>(List.of("D_INTRO", "D_INTER", "D_VICTOR", "D_BUNNY"));
        for (int e = 1; e <= 4; e++) for (int m = 1; m <= 9; m++) names.add("D_E" + e + "M" + m);
        for (String n : names) {
            var b = wad.require(n);
            byte[] data = new byte[b.remaining()];
            b.get(data);
            Sequence seq = MidiSystem.getSequence(new ByteArrayInputStream(Mus.toMidi(data)));
            assertTrue(seq.getMicrosecondLength() > 5_000_000, n + " dure plus de 5 s : " + seq.getMicrosecondLength());
            assertTrue(events(seq).stream().anyMatch(ev -> ev.command() == ShortMessage.NOTE_ON), n + " a des notes");
        }
    }
}
