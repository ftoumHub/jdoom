package dev.hellftoum.jdoom;

import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;

/**
 * État du clavier. Accepte ZQSD (AZERTY) et WASD (QWERTY), flèches pour tourner.
 */
public final class Input extends KeyAdapter {

    private final boolean[] keys = new boolean[1024];
    private final boolean[] hits = new boolean[1024];
    /** Touches appuyées, dans l'ordre, pour les menus et écrans (les ev_keydown de Doom). */
    private final java.util.ArrayDeque<Integer> pressed = new java.util.ArrayDeque<>();
    /** Caractères tapés (disposition du clavier comprise), pour saisir un nom de sauvegarde. */
    private final java.util.ArrayDeque<Character> typed = new java.util.ArrayDeque<>();
    private volatile boolean restartRequested;
    private volatile boolean automapToggled;
    private double wheel;
    private volatile boolean mouseFire;
    private double mouseDx;

    public void setMouseFire(boolean down) {
        mouseFire = down;
    }

    public boolean mouseFire() {
        return mouseFire;
    }

    public synchronized void addMouseDx(double dx) {
        mouseDx += dx;
    }

    public synchronized double consumeMouseDx() {
        double d = mouseDx;
        mouseDx = 0;
        return d;
    }

    /** Molette : crans accumulés depuis le dernier appel (négatif = vers l'avant). */
    public synchronized void addWheel(double notches) {
        wheel += notches;
    }

    public synchronized double consumeWheel() {
        double w = wheel;
        wheel = 0;
        return w;
    }

    /** Vrai une seule fois par appui sur la touche. */
    public synchronized boolean consume(int code) {
        boolean h = hits[code];
        hits[code] = false;
        return h;
    }

    /** Prochaine touche appuyée depuis le dernier appel, -1 s'il n'y en a plus. */
    public synchronized int pollKey() {
        Integer k = pressed.poll();
        return k == null ? -1 : k;
    }

    /** Prochain caractère tapé, ou 0 s'il n'y en a plus. */
    public synchronized char pollTyped() {
        Character c = typed.poll();
        return c == null ? 0 : c;
    }

    @Override
    public void keyTyped(KeyEvent e) {
        type(e.getKeyChar());
    }

    /** Un caractère tapé (clavier, ou tests). Les caractères de contrôle sont ignorés. */
    public synchronized void type(char c) {
        if (c >= ' ' && c != KeyEvent.CHAR_UNDEFINED && c != 127 && typed.size() < 64) typed.add(c);
    }

    /**
     * Oublie les appuis en attente (touches prises par le menu, changement d'écran) : sans cela,
     * un « 1 » tapé dans le menu changerait d'arme en revenant au jeu. Les touches tenues restent.
     */
    public synchronized void clearHits() {
        java.util.Arrays.fill(hits, false);
        pressed.clear();
        typed.clear();
        restartRequested = automapToggled = false;
        mouseDx = 0;
        wheel = 0;
    }

    /** Relâche tout (perte du focus de la fenêtre). */
    public synchronized void releaseAll() {
        java.util.Arrays.fill(keys, false);
        mouseFire = false;
        clearHits();
    }

    public boolean isDown(int code) {
        return keys[code];
    }

    @Override
    public void keyPressed(KeyEvent e) {
        press(e.getKeyCode());
    }

    /** Appui sur une touche (clavier, ou tests et automatisation). */
    public synchronized void press(int c) {
        if (c >= 0 && c < keys.length) {
            if (!keys[c]) {
                hits[c] = true;
                if (pressed.size() < 64) pressed.add(c);
            }
            keys[c] = true;
        }
        if (c == KeyEvent.VK_R) restartRequested = true;
        if (c == KeyEvent.VK_TAB) automapToggled = true;
    }

    @Override
    public void keyReleased(KeyEvent e) {
        release(e.getKeyCode());
    }

    public synchronized void release(int c) {
        if (c >= 0 && c < keys.length) keys[c] = false;
    }

    /** Appui bref : enfoncée puis relâchée. */
    public void tap(int c) {
        press(c);
        release(c);
    }

    private boolean down(int code) { return keys[code]; }

    public boolean forward()     { return down(KeyEvent.VK_Z) || down(KeyEvent.VK_W) || down(KeyEvent.VK_UP); }
    public boolean backward()    { return down(KeyEvent.VK_S) || down(KeyEvent.VK_DOWN); }
    public boolean strafeLeft()  { return down(KeyEvent.VK_Q) || down(KeyEvent.VK_A); }
    public boolean strafeRight() { return down(KeyEvent.VK_D); }
    public boolean turnLeft()    { return down(KeyEvent.VK_LEFT); }
    public boolean turnRight()   { return down(KeyEvent.VK_RIGHT); }
    public boolean fire()        { return down(KeyEvent.VK_SPACE) || down(KeyEvent.VK_CONTROL); }
    public boolean run()         { return down(KeyEvent.VK_SHIFT); }

    public boolean consumeRestart() {
        boolean r = restartRequested;
        restartRequested = false;
        return r;
    }

    public boolean consumeAutomapToggle() {
        boolean r = automapToggled;
        automapToggled = false;
        return r;
    }
}
