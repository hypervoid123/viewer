package lhs.finalproject;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.ArrayList;

/**
 * Main pipeline runner for entire project. Runs through all main processes of the pipeline in sequence.
 */
public class MainRunner {

    public final float voxelSizeCm = 0.1f;
    public final String[] directions = {"Front", "Back", "Left", "Right", "Top", "Bottom"};
    public File scanFolder;

    /**
     * Default constructor with no input parameters.
     */
    public MainRunner() {
        this.scanFolder = getLatestScanFolder();
    }

    /**
     * Main method for running the pipeline. Performs all necessary processes in order.
     * @return
     * @throws IOException
     * @throws InterruptedException
     */
    public float[][][] runPipeline() throws IOException, InterruptedException {
        System.out.println("Processing scan: " + scanFolder.getName());

        float[][][] heightMaps = new float[6][][];
        double[][] objectDimsCm = new double[6][];

        for (int i = 0; i < directions.length; i++) {
            String currDir = directions[i];
            System.out.println("\n======= " + currDir + " =======");

            File jpegFile = new File(scanFolder, currDir + ".jpeg");
            File heicFile = new File(scanFolder, currDir + ".HEIC");

            rotateIfNeeded(jpegFile);

            BufferedImage jpeg = ImageIO.read(jpegFile);
            if (jpeg == null) {
                throw new IOException("Could not load: " + jpegFile.getPath());
            }

            CannyEdgeDetector canny = new CannyEdgeDetector();
            BufferedImage cannyMask = canny.detect(jpeg);

            ImageIO.write(cannyMask, "png", new File(scanFolder, currDir + "_canny.png"));
            System.out.println("Canny mask saved.");

            image_dimensions dims = new image_dimensions();
            int[][] arr = dims.toArray(cannyMask);
            dims.pixelSize(arr);
            System.out.printf("PPI: %.2f px/cm%n", dims.PPI);
            if (dims.coinMinX >= 0) {
                int buf = 5;
                Graphics2D g2d = cannyMask.createGraphics();
                g2d.setColor(Color.WHITE);
                g2d.fillRect(
                        dims.coinMinX - buf,
                        dims.coinMinY - buf,
                        (dims.coinMaxX - dims.coinMinX) + 2 * buf,
                        (dims.coinMaxY - dims.coinMinY) + 2 * buf
                );
                g2d.dispose();
                ImageIO.write(cannyMask, "png", new File(scanFolder, currDir + "_canny_erased.png"));
            } else {
                System.out.println("    [MainRunner][WARN] No coin found for " + currDir
                        + " - PPI is unreliable and nothing was erased.");
            }
            String heicPath = heicFile.exists() ? heicFile.getPath() : null;
            DepthPuller depth = new DepthPuller();
            DepthPuller.Result res = depth.run(jpegFile.getPath(), heicPath, cannyMask, dims.PPI, -1);

            heightMaps[i] = res.heightMap;
            objectDimsCm[i] = res.dimsCm;
            System.out.printf("Object: %.2f cm wide x %.2f cm tall%n", objectDimsCm[i][0], objectDimsCm[i][1]);
            System.out.printf("Height map: %dx%d px (max height %.2f cm).%n",
                    heightMaps[i][0].length, heightMaps[i].length, depth.maxHeightCm);
        }

        System.out.println("\n======= Building voxel grid =======");
        float[][][] voxelGrid = buildVoxelGrid(heightMaps, objectDimsCm);

        System.out.println("\nDone. Voxel grid ready for downstream processing.");
        return voxelGrid;
    }

    /**
     * Builds the voxel grid by carving a solid block according to the silhouettes in each view's height map.
     * @param heightMaps
     * @param objectDimsCm
     * @return
     */
    public float[][][] buildVoxelGrid(float[][][] heightMaps, double[][] objectDimsCm) {
        double objX = median4(objectDimsCm[0][0], objectDimsCm[1][0], objectDimsCm[4][0], objectDimsCm[5][0]);
        double objY = median4(objectDimsCm[0][1], objectDimsCm[1][1], objectDimsCm[2][1], objectDimsCm[3][1]);
        double objZ = median4(objectDimsCm[2][0], objectDimsCm[3][0], objectDimsCm[4][1], objectDimsCm[5][1]);

        int gridX = Math.max(1, (int)(objX / voxelSizeCm));
        int gridY = Math.max(1, (int)(objY / voxelSizeCm));
        int gridZ = Math.max(1, (int)(objZ / voxelSizeCm));

        System.out.printf("Physical object size: %.2f x %.2f x %.2f cm%n", objX, objY, objZ);
        System.out.printf("Voxel grid: %d(X) x %d(Y) x %d(Z) = %,d voxels%n", gridX, gridY, gridZ, (long) gridX * gridY * gridZ);
        long voxelCount = (long) gridX * gridY * gridZ;
        if (voxelCount > 200_000_000L) {
            throw new RuntimeException("Voxel grid too large (" + voxelCount + " voxels). "
                    + "A view's PPI is almost certainly wrong - check the per-view dims above "
                    + "and the *_canny.png masks.");
        }

        boolean[][][] solid = new boolean[gridZ][gridY][gridX];
        float[][][] grid = new float[gridZ][gridY][gridX];

        for (int z = 0; z < gridZ; z++) {
            for (int y = 0; y < gridY; y++) {
                for (int x = 0; x < gridX; x++) {
                    solid[z][y][x] = true;
                }
            }
        }
        stampLeft(heightMaps[0], solid, grid, gridX, gridY, gridZ);
        stampRight(heightMaps[1], solid, grid, gridX, gridY, gridZ);
        stampBack(heightMaps[2], solid, grid, gridX, gridY, gridZ);
        stampFront(heightMaps[3], solid, grid, gridX, gridY, gridZ);
        stampTop(heightMaps[4], solid, grid, gridX, gridY, gridZ);
        stampBottom(heightMaps[5], solid, grid, gridX, gridY, gridZ);
        for (int gz = 0; gz < gridZ; gz++)
            for (int gy = 0; gy < gridY; gy++)
                for (int gx = 0; gx < gridX; gx++)
                    grid[gz][gy][gx] = solid[gz][gy][gx] ? 1f : 0f;

        return grid;
    }

    /**
     * Finds the bounding box of the object in the height map.
     * @param heightMap
     * @return
     */
    private int[] objectBounds(float[][] heightMap) {
        int h = heightMap.length, w = heightMap[0].length;
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (heightMap[y][x] > 0f) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
        if (maxX < 0) return new int[]{0, 0, w - 1, h - 1};
        return new int[]{minX, minY, maxX, maxY};
    }

    /**
     * Returns a boolean map of the silhouette.
     * @param heightMap
     * @param gw
     * @param gh
     * @param flipW
     * @return
     */ 
    private boolean[][] silhouette(float[][] heightMap, int gw, int gh, boolean flipW) {
        return silhouette(heightMap, gw, gh, flipW, false);
    }

    /**
     * Returns a boolean map of the silhouette.
     * @param heightMap
     * @param gw
     * @param gh
     * @param flipW
     * @param flipH
     * @return
     */
    private boolean[][] silhouette(float[][] heightMap, int gw, int gh, boolean flipW, boolean flipH) {
        int[] b = objectBounds(heightMap);
        int minX = b[0], minY = b[1], maxX = b[2], maxY = b[3];
        int bw = Math.max(1, maxX - minX), bh = Math.max(1, maxY - minY);

        boolean[][] occ = new boolean[gh][gw];
        for (int j = 0; j < gh; j++) {
            int gj = flipH ? (gh - 1 - j) : j;
            int py = minY + (int)((gj + 0.5f) / gh * bh);
            py = Math.min(maxY, Math.max(minY, py));
            for (int i = 0; i < gw; i++) {
                int gi = flipW ? (gw - 1 - i) : i;
                int px = minX + (int)((gi + 0.5f) / gw * bw);
                px = Math.min(maxX, Math.max(minX, px));
                occ[j][i] = heightMap[py][px] > 0f;
            }
        }

        boolean[][] er = new boolean[gh][gw];
        for (int j = 0; j < gh; j++)
            for (int i = 0; i < gw; i++) {
                if (!occ[j][i]) continue;
                boolean edge = (j == 0 || j == gh-1 || i == 0 || i == gw-1)
                        || !occ[j-1][i] || !occ[j+1][i] || !occ[j][i-1] || !occ[j][i+1];
                er[j][i] = !edge;
            }
        return er;
    }

    /**
     * Stamps front view
     * @param heightMap
     * @param solid
     * @param grid
     * @param gridX
     * @param gridY
     * @param gridZ
     */
    public void stampFront(float[][] heightMap, boolean[][][] solid, float[][][] grid, int gridX, int gridY, int gridZ) {
        boolean[][] occ = silhouette(heightMap, gridX, gridY, false); // spans X (cols), Y (rows)
        for (int gy = 0; gy < gridY; gy++)
            for (int gx = 0; gx < gridX; gx++)
                if (!occ[gy][gx])
                    for (int gz = 0; gz < gridZ; gz++) solid[gz][gy][gx] = false;
        System.out.println("Stamped: Front");
    }

    /**
     * Stamps back view
     * @param heightMap
     * @param solid
     * @param grid
     * @param gridX
     * @param gridY
     * @param gridZ
     */
    public void stampBack(float[][] heightMap, boolean[][][] solid, float[][][] grid, int gridX, int gridY, int gridZ) {
        boolean[][] occ = silhouette(heightMap, gridX, gridY, true);  // mirrored in X
        for (int gy = 0; gy < gridY; gy++)
            for (int gx = 0; gx < gridX; gx++)
                if (!occ[gy][gx])
                    for (int gz = 0; gz < gridZ; gz++) solid[gz][gy][gx] = false;
        System.out.println("Stamped: Back");
    }

    /**
     * Stamps left view
     * @param heightMap
     * @param solid
     * @param grid
     * @param gridX
     * @param gridY
     * @param gridZ
     */
    public void stampLeft(float[][] heightMap, boolean[][][] solid, float[][][] grid, int gridX, int gridY, int gridZ) {
        boolean[][] occ = silhouette(heightMap, gridZ, gridY, false); // spans Z (cols), Y (rows)
        for (int gy = 0; gy < gridY; gy++)
            for (int gz = 0; gz < gridZ; gz++)
                if (!occ[gy][gz])
                    for (int gx = 0; gx < gridX; gx++) solid[gz][gy][gx] = false;
        System.out.println("Stamped: Left");
    }

    /**
     * Stamps right view
     * @param heightMap
     * @param solid
     * @param grid
     * @param gridX
     * @param gridY
     * @param gridZ
     */
    public void stampRight(float[][] heightMap, boolean[][][] solid, float[][][] grid, int gridX, int gridY, int gridZ) {
        boolean[][] occ = silhouette(heightMap, gridZ, gridY, true);  // mirrored in Z
        for (int gy = 0; gy < gridY; gy++)
            for (int gz = 0; gz < gridZ; gz++)
                if (!occ[gy][gz])
                    for (int gx = 0; gx < gridX; gx++) solid[gz][gy][gx] = false;
        System.out.println("Stamped: Right");
    }

    /**
     * Stamps top view
     * @param heightMap
     * @param solid
     * @param grid
     * @param gridX
     * @param gridY
     * @param gridZ
     */
    public void stampTop(float[][] heightMap, boolean[][][] solid, float[][][] grid, int gridX, int gridY, int gridZ) {
        boolean[][] occ = silhouette(heightMap, gridX, gridZ, false, false); // spans X (cols), Z (rows)
        for (int gz = 0; gz < gridZ; gz++)
            for (int gx = 0; gx < gridX; gx++)
                if (!occ[gz][gx])
                    for (int gy = 0; gy < gridY; gy++) solid[gz][gy][gx] = false;
        System.out.println("Stamped: Top");
    }

    /**
     * Stamps bottom view
     * @param heightMap
     * @param solid
     * @param grid
     * @param gridX
     * @param gridY
     * @param gridZ
     */
    public void stampBottom(float[][] heightMap, boolean[][][] solid, float[][][] grid, int gridX, int gridY, int gridZ) {
        boolean[][] occ = silhouette(heightMap, gridX, gridZ, false, true);  // Z (rows) mirrored
        for (int gz = 0; gz < gridZ; gz++)
            for (int gx = 0; gx < gridX; gx++)
                if (!occ[gz][gx])
                    for (int gy = 0; gy < gridY; gy++) solid[gz][gy][gx] = false;
        System.out.println("Stamped: Bottom");
    }

//    public File getLatestScanFolder() {
//        File downloads = new File(System.getProperty("user.home") + "/Downloads");
//        File[] allFiles = downloads.listFiles();
//
//        File latest = null;
//        long maxTs = -1;
//
//        if (allFiles != null) {
//            for (int i = 0; i < allFiles.length; i++) {
//                File f = allFiles[i];
//                if (f.isDirectory() && f.getName().startsWith("scan_")) {
//                    long ts = Long.parseLong(f.getName().replace("scan_", ""));
//                    if (ts > maxTs) {
//                        maxTs = ts;
//                        latest = f;
//                    }
//                }
//            }
//        }
//
//        if (latest == null) {
//            throw new RuntimeException("No scan_ folders found in ~/Downloads");
//        }
//
//        System.out.println("Found: " + latest.getAbsolutePath());
//        return latest;
//    }

    /**
     * Returns the latest scan folder in the Downloads directory.
     * This method is currently hardcoded to specific folder, should be modified in future.
     * @return
     */
    public File getLatestScanFolder() {
        File debugFolder = new File(System.getProperty("user.home") + "/Downloads/scan_1780114469352");

        if (!debugFolder.exists() || !debugFolder.isDirectory()) {
            throw new RuntimeException("Debug folder not found: " + debugFolder.getAbsolutePath());
        }
        File[] allFiles = debugFolder.listFiles();
        if (allFiles != null) {
            for (int i = 0; i < allFiles.length; i++) {
                File f = allFiles[i];
                String name = f.getName();

                boolean isJpeg = name.endsWith(".jpeg");
                boolean isHeic = name.endsWith(".heic");
                boolean isZip = name.equals("upload.zip");

                if (!isJpeg && !isHeic && !isZip) {
                    boolean deleted = f.delete();
                    if (deleted) {
                        System.out.println("Cleaned up old output: " + name);
                    } else {
                        System.out.println("Failed to delete: " + name);
                    }
                }
            }
        }

        System.out.println("Using debug folder: " + debugFolder.getAbsolutePath());
        return debugFolder;
    }

    /**
     * Checks the image's orientation and determines if rotation is necessary. If so, 
     * performs rotation through rotateImage().
     * @param imageFile
     * @throws IOException
     * @throws InterruptedException
     */
    public void rotateIfNeeded(File imageFile) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder("exiftool", "-Orientation", "-n", imageFile.getPath());
        pb.redirectErrorStream(true);
        Process proc = pb.start();

        BufferedReader reader = new BufferedReader(new InputStreamReader(proc.getInputStream()));
        String line;
        int orientation = 1;
        while ((line = reader.readLine()) != null) {
            if (line.contains("Orientation")) {
                try {
                    orientation = Integer.parseInt(line.split(":")[1].trim());
                } catch (NumberFormatException ignored) {}
            }
        }
        proc.waitFor();

        if (orientation == 1) return;

        int degrees = 0;
        if (orientation == 6) {
            degrees = 90;
        } else if (orientation == 3) {
            degrees = 180;
        } else if (orientation == 8) {
            degrees = 270;
        }

        if (degrees == 0) return;

        BufferedImage rotated = rotateImage(ImageIO.read(imageFile), degrees);
        ImageIO.write(rotated, "jpeg", imageFile);
        System.out.println("Rotated " + degrees + "°: " + imageFile.getName());
    }

    /**
     * Rotates the given image by speficied amount of degrees. Run from rotateIfNeeded().
     * @param src
     * @param degrees
     * @return
     */
    public BufferedImage rotateImage(BufferedImage src, int degrees) {
        int w = src.getWidth();
        int h = src.getHeight();
        int newW = (degrees == 90 || degrees == 270) ? h : w;
        int newH = (degrees == 90 || degrees == 270) ? w : h;

        BufferedImage out = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.translate(newW / 2.0, newH / 2.0);
        g.rotate(Math.toRadians(degrees));
        g.translate(-w / 2.0, -h / 2.0);
        g.drawImage(src, 0, 0, null);
        g.dispose();

        return out;
    }

    /**
     * Returns the maximum of four input values.
     * @param a
     * @param b
     * @param c
     * @param d
     * @return
     */
    public double max4(double a, double b, double c, double d) {
        return Math.max(Math.max(a, b), Math.max(c, d));
    }

    /** Median of four values (mean of the middle two after sorting). Robust to one
     *  contaminated view, unlike max4 which actively selects the largest error. */
    public double median4(double a, double b, double c, double d) {
        double[] v = {a, b, c, d};
        java.util.Arrays.sort(v);
        return (v[1] + v[2]) / 2.0;
    }

    public int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

//    public static void main(String[] args) {
//        try {
//            MainRunner runner = new MainRunner();
//            runner.runPipeline();
//            DepthPuller.stopWorker();   // cleanly stop the persistent DA3 worker
//            System.exit(0);
//        } catch (IOException | InterruptedException e) {
//            System.out.println("Error: Pipeline failed.");
//            e.printStackTrace();
//            DepthPuller.stopWorker();
//            System.exit(1);
//        }
//    }
}