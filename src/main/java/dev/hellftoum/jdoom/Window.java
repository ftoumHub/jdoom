package dev.hellftoum.jdoom;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.AWTException;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.image.BufferStrategy;
import java.awt.image.BufferedImage;

/**
 * La fenêtre du jeu et sa boucle d'affichage (I_InitGraphics, I_FinishUpdate de i_video.c).
 * <p>
 * L'image du jeu garde le rapport 4:3 de l'écran d'origine, agrandie au mieux avec des bandes
 * noires : la fenêtre est redimensionnable. F11 ou Alt+Entrée bascule en plein écran
 * (plein écran exclusif de Java quand le système le permet, sinon fenêtre sans bord à la taille
 * de l'écran) ; le curseur y est masqué.
 * <p>
 * En jeu (hors menu et pause), la souris est capturée comme dans Doom (I_GrabMouse) : le curseur
 * est masqué et ramené au centre de la fenêtre après chaque mouvement, si bien qu'on peut tourner
 * sans fin. Elle est relâchée dans les menus et quand la fenêtre perd le focus.
 */
final class Window {

    static final int WIDTH = 960, HEIGHT = 720;

    private final JFrame frame;
    private final Canvas canvas = new Canvas();
    private final Input input = new Input();
    private final Main.Scene scene;
    /** Tenu pendant l'affichage d'une image et pendant le passage fenêtre / plein écran. */
    private final Object displayLock = new Object();
    private final Cursor hiddenCursor = Toolkit.getDefaultToolkit().createCustomCursor(
        new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), new Point(), "vide");
    private boolean fullScreen;
    private Rectangle windowBounds;
    private int lastMouseX = -1;
    /** Pour ramener le curseur au centre ; null si le système ne le permet pas. */
    private final Robot robot = createRobot();
    private volatile boolean grabbed;

    /** Images par seconde au plus ; 0 : la fréquence de l'écran. */
    private final int maxFps;

    /** À appeler sur le thread de Swing. {@code maxFps} : 0 pour suivre la fréquence de l'écran. */
    Window(String title, Main.Scene scene, boolean fullScreen, int maxFps) {
        this.scene = scene;
        this.maxFps = maxFps;
        frame = new JFrame(title);
        canvas.setPreferredSize(new Dimension(WIDTH, HEIGHT));
        canvas.setBackground(Color.BLACK);
        canvas.setIgnoreRepaint(true);
        canvas.setFocusTraversalKeysEnabled(false);   // pour recevoir TAB
        listen();
        frame.add(canvas);
        frame.getContentPane().setBackground(Color.BLACK);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.pack();
        frame.setLocationRelativeTo(null);
        windowBounds = frame.getBounds();
        this.fullScreen = fullScreen;
        show();

        Thread loop = new Thread(this::run, "game-loop");
        loop.setDaemon(true);
        loop.start();
    }

    private void listen() {
        canvas.addKeyListener(input);
        canvas.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_F11 || e.getKeyCode() == KeyEvent.VK_ENTER && e.isAltDown()) {
                    SwingUtilities.invokeLater(Window.this::toggleFullScreen);
                }
            }
        });
        canvas.addMouseWheelListener(e -> input.addWheel(e.getPreciseWheelRotation()));
        canvas.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) input.setMouseFire(true);
                canvas.requestFocus();
            }
            @Override public void mouseReleased(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) input.setMouseFire(false);
            }
        });
        canvas.addFocusListener(new FocusAdapter() {
            @Override public void focusLost(FocusEvent e) {
                input.releaseAll();                    // pas de touche « collée » en revenant
                setGrab(false);
            }
        });
        canvas.addMouseMotionListener(new MouseMotionAdapter() {
            private void track(MouseEvent e) {
                if (grabbed && robot != null) {
                    Point c = centerOnScreen();
                    int dx = e.getXOnScreen() - c.x;
                    if (dx != 0 || e.getYOnScreen() != c.y) {
                        input.addMouseDx(dx);
                        robot.mouseMove(c.x, c.y);
                    }
                    return;
                }
                if (lastMouseX >= 0) input.addMouseDx(e.getX() - lastMouseX);
                lastMouseX = e.getX();
            }
            @Override public void mouseMoved(MouseEvent e) { track(e); }
            @Override public void mouseDragged(MouseEvent e) { track(e); }
        });
    }

    // ================================================================== souris

    private static Robot createRobot() {
        try {
            return new Robot();
        } catch (AWTException | SecurityException | UnsupportedOperationException e) {
            return null;
        }
    }

    private Point centerOnScreen() {
        Point p = canvas.getLocationOnScreen();
        return new Point(p.x + canvas.getWidth() / 2, p.y + canvas.getHeight() / 2);
    }

    /** Capture ou relâche la souris (sur le thread de Swing). */
    private void setGrab(boolean grab) {
        if (grab == grabbed) return;
        grabbed = grab;
        lastMouseX = -1;
        if (grab && robot != null && canvas.isShowing()) {
            Point c = centerOnScreen();
            robot.mouseMove(c.x, c.y);
        }
        canvas.setCursor(grab || fullScreen ? hiddenCursor : Cursor.getDefaultCursor());
    }

    /** Appelé à chaque image : la scène dit si elle veut la souris, la fenêtre doit avoir le focus. */
    private void updateGrab() {
        boolean want = scene.grabMouse() && canvas.isFocusOwner() && robot != null;
        if (want != grabbed) SwingUtilities.invokeLater(() -> setGrab(scene.grabMouse() && canvas.isFocusOwner() && robot != null));
    }

    // ================================================================== fenêtre / plein écran

    void toggleFullScreen() {
        synchronized (displayLock) {
            if (!fullScreen) windowBounds = frame.getBounds();
            fullScreen = !fullScreen;
            GraphicsDevice device = frame.getGraphicsConfiguration().getDevice();
            if (device.getFullScreenWindow() == frame) device.setFullScreenWindow(null);
            frame.dispose();                     // obligatoire pour changer la bordure
            show();
        }
    }

    private void show() {
        GraphicsDevice device = frame.getGraphicsConfiguration().getDevice();
        if (frame.isUndecorated() != fullScreen) {
            // la bordure ne change que sur une fenêtre non affichable (pack() l'a rendue affichable)
            if (frame.isDisplayable()) frame.dispose();
            frame.setUndecorated(fullScreen);
        }
        frame.setResizable(!fullScreen);
        if (fullScreen) {
            if (device.isFullScreenSupported()) {
                device.setFullScreenWindow(frame);
            } else {
                frame.setBounds(device.getDefaultConfiguration().getBounds());
                frame.setVisible(true);
            }
            canvas.setCursor(hiddenCursor);
        } else {
            frame.setBounds(windowBounds);
            frame.setVisible(true);
            canvas.setCursor(grabbed ? hiddenCursor : Cursor.getDefaultCursor());
        }
        lastMouseX = -1;                         // pas de saut de la vue au changement de mode
        canvas.createBufferStrategy(2);
        canvas.requestFocus();
    }

    // ================================================================== boucle

    /**
     * Cadence d'affichage : celle demandée, sinon la fréquence de l'écran (70 Hz, celle du mode
     * VGA de Doom, si elle est inconnue). Les tics restent à 35 Hz : les images intermédiaires
     * sont interpolées par le rendu.
     */
    static int frameRate(int maxFps, int screenHz) {
        if (maxFps > 0) return maxFps;
        return screenHz > 0 ? screenHz : 70;
    }

    private int screenRefreshRate() {
        try {
            return frame.getGraphicsConfiguration().getDevice().getDisplayMode().getRefreshRate();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /**
     * La boucle : une image par échéance. Les échéances sont absolues (la suivante = la
     * précédente + une période), si bien qu'un réveil en retard ne décale pas les suivantes ; on
     * dort jusqu'à 1 ms de l'échéance, puis on attend activement le reste, car la précision de
     * {@code Thread.sleep} varie selon le système. Une image très en retard recale l'horloge.
     */
    private void run() {
        final long frameNs = 1_000_000_000L / frameRate(maxFps, screenRefreshRate());
        long last = System.nanoTime();
        long deadline = last;
        while (true) {
            long now = System.nanoTime();
            double dt = Math.min(0.05, (now - last) / 1e9);
            last = now;

            BufferedImage image = scene.step(dt, input);
            present(image);
            updateGrab();

            deadline += frameNs;
            long wait = deadline - System.nanoTime();
            if (wait < -frameNs) {
                deadline = System.nanoTime();             // trop en retard : on repart d'ici
                continue;
            }
            try {
                if (wait > 2_000_000) Thread.sleep((wait - 1_000_000) / 1_000_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            while (System.nanoTime() < deadline) Thread.onSpinWait();
        }
    }

    /** Affiche l'image en 4:3, centrée, au plus grand qui tienne dans la fenêtre. */
    private void present(BufferedImage image) {
        synchronized (displayLock) {
            if (!canvas.isDisplayable()) return;
            BufferStrategy bs = canvas.getBufferStrategy();
            if (bs == null) return;
            Rectangle r = letterbox(canvas.getWidth(), canvas.getHeight());
            try {
                do {
                    do {
                        Graphics2D g = (Graphics2D) bs.getDrawGraphics();
                        g.setColor(Color.BLACK);
                        g.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
                        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                        g.drawImage(image, r.x, r.y, r.width, r.height, null);
                        g.dispose();
                    } while (bs.contentsRestored());
                    bs.show();
                } while (bs.contentsLost());
            } catch (IllegalStateException e) {
                // tampons perdus pendant un changement de mode : image suivante
            }
        }
    }

    /** Plus grand rectangle 4:3 centré dans w × h. */
    static Rectangle letterbox(int w, int h) {
        int rw = w, rh = h;
        if ((long) w * 3 > (long) h * 4) rw = h * 4 / 3;
        else rh = w * 3 / 4;
        return new Rectangle((w - rw) / 2, (h - rh) / 2, Math.max(1, rw), Math.max(1, rh));
    }
}
