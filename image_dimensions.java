package lhs.finalproject;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Stack;

/**
 * Given the gray-scale image, finds the coin and the object. Performs image processing.
 */
public class image_dimensions {
    public final double refSize = 2.426;
    public double PPI;
    public int mainEdge = -1;
    private double objectWidth, objectHeight;


    /** Calculates circularity of a blob is to determine whether it's the reference coin or not */
    double circularity(int[] b) {
        if (b[5] <= 0) return 0;
        return 4.0 * Math.PI * b[4] / ((double) b[5] * b[5]);
    }

    /** bnw image -> 2d array of ARGB ints */
    public int[][] toArray(BufferedImage bnwPhoto) {
        int width = bnwPhoto.getWidth();
        int height = bnwPhoto.getHeight();
        int[][] out = new int[height][width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                out[y][x] = bnwPhoto.getRGB(x, y);
            }
        }
        return out;
    }

    /** find blobs, pick the object + the round coin, then set PPI and the object size */
    public void pixelSize(int[][] img) {
        int height = img.length;
        int width = img[0].length;
        int black = -16777216; // Pure black
        long total = (long) height * width;

        boolean[][] visited = new boolean[height][width];
        ArrayList<int[]> blobs = new ArrayList<>();

        // DFS to find all blobs of black pixels
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (img[y][x] == black && !visited[y][x]) {
                    int[] blob = new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, -1, -1, 0, 0};
                    Stack<int[]> stack = new Stack<>();
                    stack.push(new int[]{y, x});
                    visited[y][x] = true;

                    while (!stack.isEmpty()) {
                        int[] curr = stack.pop();
                        int cy = curr[0], cx = curr[1];
                        blob[4]++;

                        if (cx < blob[0]) blob[0] = cx;
                        if (cx > blob[2]) blob[2] = cx;
                        if (cy < blob[1]) blob[1] = cy;
                        if (cy > blob[3]) blob[3] = cy;

                        if (cy == 0        || img[cy-1][cx] != black) blob[5]++;
                        if (cy == height-1 || img[cy+1][cx] != black) blob[5]++;
                        if (cx == 0        || img[cy][cx-1] != black) blob[5]++;
                        if (cx == width-1  || img[cy][cx+1] != black) blob[5]++;
                        
                        
                        
                        // Check 4 neighbors for traversal
                        if (cy > 0 && img[cy-1][cx] == black && !visited[cy-1][cx]) { visited[cy-1][cx] = true; stack.push(new int[]{cy-1, cx}); }
                        if (cy < height-1 && img[cy+1][cx] == black && !visited[cy+1][cx]) { visited[cy+1][cx] = true; stack.push(new int[]{cy+1, cx}); }
                        if (cx > 0 && img[cy][cx-1] == black && !visited[cy][cx-1]) { visited[cy][cx-1] = true; stack.push(new int[]{cy, cx-1}); }
                        if (cx < width-1 && img[cy][cx+1] == black && !visited[cy][cx+1]) { visited[cy][cx+1] = true; stack.push(new int[]{cy, cx+1}); }
                    }

                    if (blob[4] > 50) {
                        blobs.add(blob);
                    }
                }
            }
        }
        if (blobs.size() < 2) {
            PPI = 100;
            return;
        }

        blobs.sort((a, b) -> Integer.compare(b[4], a[4]));
        int[] obj = blobs.get(0);

        double minCoin = Math.max(200.0, total / 2000.0);
        int[] coin = null;
        double best = Double.MAX_VALUE;
        for (int[] bl : blobs) {
            if (bl == obj) continue;
            if (bl[4] < minCoin) continue;     // skip specks
            double score = Math.abs(circularity(bl) - 1.0);
            if (score < best) { best = score; coin = bl; }
        }

        if (coin == null) {
            PPI = 100;
            return;
        }

        double coinDia = 2.0 * Math.sqrt(coin[4] / Math.PI);
        PPI = coinDia / refSize;
        if (coin[0] > obj[2]) {
            mainEdge = obj[2] + (coin[0] - obj[2]) / 2;
        } else {
            mainEdge = width;
        }

        coinMinX = coin[0]; coinMaxX = coin[2]; coinMinY = coin[1]; coinMaxY = coin[3];
        objMinX = obj[0]; objMaxX = obj[2]; objMinY = obj[1]; objMaxY = obj[3];

        objectWidth = (obj[2] - obj[0]) / PPI;
        objectHeight = (obj[3] - obj[1]) / PPI;
    }

    public int coinMinX = -1, coinMaxX = -1, coinMinY = -1, coinMaxY = -1;
    public int objMinX = -1, objMaxX = -1, objMinY = -1, objMaxY = -1;

    /** the measured object width and height (in refSize units) */
    public double[] mainDimensions(int[][] img) {
        return new double[]{objectWidth, objectHeight};
    }

    /** full path: image -> array -> measure -> width/height */
    public double[] findDimensions(BufferedImage img) {
        int[][] arr = toArray(img);
        pixelSize(arr);
        return mainDimensions(arr);
    }
}