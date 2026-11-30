package dev.hellftoum.jdoom.wad;

/**
 * Texture murale composée à partir de patches, stockée colonne par colonne.
 * {@code solid[i]} est faux là où aucun patch ne couvre le pixel (grilles, barreaux).
 */
public record WallTexture(String name, int width, int height, byte[] pixels, boolean[] solid) {

    public int at(int x, int y) {
        return pixels[x * height + y] & 0xFF;
    }
}
