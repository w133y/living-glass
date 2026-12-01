package com.w1z4r_d.residuum.assets;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Iterator;

/** A picture as ARGB pixels, row by row from the top left. */
public final class Img {
    /** The largest side a texture from a file may have: the mod's own are 128 at most. */
    public static final int MAX_SIDE = 512;

    public final int w, h;
    public final int[] px;

    public Img(int w, int h) {
        this(w, h, new int[w * h]);
    }

    private Img(int w, int h, int[] px) {
        this.w = w;
        this.h = h;
        this.px = px;
    }

    public Img copy() {
        return new Img(w, h, px.clone());
    }

    public int get(int x, int y) {
        return px[y * w + x];
    }

    public void set(int x, int y, int argb) {
        px[y * w + x] = argb;
    }

    public boolean in(int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h;
    }

    public boolean same(Img o) {
        return o != null && o.w == w && o.h == h && Arrays.equals(o.px, px);
    }

    /** This picture brought to w x h by nearest pixel, for a picture of another size dropped onto a texture. */
    public Img fit(int tw, int th) {
        if (tw == w && th == h) {
            return copy();
        }
        Img out = new Img(tw, th);
        for (int y = 0; y < th; y++) {
            for (int x = 0; x < tw; x++) {
                out.set(x, y, get(x * w / tw, y * h / th));
            }
        }
        return out;
    }

    /** A PNG from anyone: refused if it is not a picture or is too big, its size read before any pixel. */
    public static Img read(InputStream in) throws IOException {
        BufferedImage b;
        try (ImageInputStream stream = ImageIO.createImageInputStream(in)) {
            Iterator<ImageReader> readers = stream == null ? null : ImageIO.getImageReaders(stream);
            if (readers == null || !readers.hasNext()) {
                throw new IOException("not a picture");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) {
                    throw new IOException("bigger than " + MAX_SIDE + " px");
                }
                b = reader.read(0);
            } finally {
                reader.dispose();
            }
        }
        Img img = new Img(b.getWidth(), b.getHeight());
        b.getRGB(0, 0, img.w, img.h, img.px, 0, img.w);
        return img;
    }

    public static Img read(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            return read(in);
        }
    }

    public byte[] png() throws IOException {
        BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        b.setRGB(0, 0, w, h, px, 0, w);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(b, "png", out);
        return out.toByteArray();
    }

    public void write(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        Files.write(path, png());
    }
}
