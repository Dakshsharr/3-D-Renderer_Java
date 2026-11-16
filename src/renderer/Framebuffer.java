package renderer;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

public final class Framebuffer{
    private final int width;
    private final int height;
    private final BufferedImage image;
    private final int[] pixels;
    private final float[] depth;

    public Framebuffer(int width, int height){
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("width and height must be positive");
        }
        this.width = width;
        this.height = height;
        this.image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        this.pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        this.depth = new float[width * height];
    }
    public int getWidth() {
        return width;
    } 
    public int getHeight() {
        return height;
    }
    public void clear(int color){
        java.util.Arrays.fill(pixels,color);
        java.util.Arrays.fill(depth, 0f);
    }
    public void copyColorsFrom(Framebuffer other) {
        if (other.width != width || other.height != height) {
            throw new IllegalArgumentException("Framebuffer sizes differ");
        }
        System.arraycopy(other.pixels, 0, pixels, 0, pixels.length);
    }
    public void setPixel(int x, int y, int color){
        if(x<0 || x>= width || y <0 || y>=height){
            return;
        }
        pixels[y*width + x] =color;
    }
    //using bresenham's line drawing algo(draws line between 2 points)
    public void drawLine(int x0, int y0, int x1, int y1, int color){
        if ((x0 < 0 && x1 < 0) || (x0 >= width && x1 >= width)
                || (y0 < 0 && y1 < 0) || (y0 >= height && y1 >= height)) {
            return;
        }

        long dx = Math.abs((long) x1 - x0);
        long dy = Math.abs((long) y1 - y0);
        long sx = (x0 < x1) ? 1 : -1;
        long sy = (y0 < y1) ? 1 : -1;
        long err = dx - dy;
        long x = x0;
        long y = y0;
        while(true){
            setPixel((int) x, (int) y, color);
            if(x == x1 && y == y1){
                break;
            }
            long e2 = 2 * err;
            if (e2 > -dy) {
                err-=dy;
                x+=sx;
            }
            if(e2 < dx){
                err+=dx;
                y+=sy;
            }

        }
    }
    private double edge(double ax, double ay, double bx, double by, double px, double py) {
        return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
    }
    public void fillTriangle(double x0, double y0, double z0,double x1, double y1, double z1,double x2, double y2, double z2,int color) {

        double area = edge(x0, y0, x1, y1, x2, y2);
        if (area == 0) {
            return;
        }

        double inv0 = 1.0 / z0;
        double inv1 = 1.0 / z1;
        double inv2 = 1.0 / z2;

        int minX = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2))));
        int maxX = Math.min(width - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2))));
        int maxY = Math.min(height - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));

        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                double px = x + 0.5;   // test the pixel's centre, not its corner
                double py = y + 0.5;

                double e0 = edge(x1, y1, x2, y2, px, py);
                double e1 = edge(x2, y2, x0, y0, px, py);
                double e2 = edge(x0, y0, x1, y1, px, py);

                boolean inside = (e0 >= 0 && e1 >= 0 && e2 >= 0)
                            || (e0 <= 0 && e1 <= 0 && e2 <= 0);
                if (!inside) {
                    continue;
                }

                double w0 = e0 / area;
                double w1 = e1 / area;
                double w2 = e2 / area;
                double invZ = w0 * inv0 + w1 * inv1 + w2 * inv2;

                int index = y * width + x;
                if (invZ > depth[index]) {
                    depth[index] = (float) invZ;
                    pixels[index] = color;
                }
            }
        }
    } 
    public BufferedImage getImage() {
    return image;
    }

}
