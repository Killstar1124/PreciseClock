import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * 用 Java2D 按 stopwatch_icon_smooth-1.svg 的几何参数重绘图标，
 * 输出各密度 mipmap 与自适应图标前景。
 *
 * 源图（480x480 逻辑坐标，透明底）：
 *   深蓝 #302D4D 描边 / 浅蓝 #A9DDF3 / 粉 #F18DA5 / 白表盘
 */
public class MakeIcon {

    static final Color NAVY = new Color(0x30, 0x2D, 0x4D);
    static final Color BLUE = new Color(0xA9, 0xDD, 0xF3);
    static final Color PINK = new Color(0xF1, 0x8D, 0xA5);
    static final Color WHITE = Color.WHITE;

    static final String RES = "app/src/main/res";

    /** 画面内容的包围盒（含描边），用于居中摆放 */
    static final double BB_X0 = 2, BB_Y0 = 0, BB_X1 = 396, BB_Y1 = 480;

    public static void main(String[] args) throws Exception {
        String[] dirs = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        int[] legacy = {48, 72, 96, 144, 192};
        int[] adaptive = {108, 162, 216, 324, 432};

        for (int i = 0; i < dirs.length; i++) {
            File dir = new File(RES, "mipmap-" + dirs[i]);
            dir.mkdirs();
            ImageIO.write(render(legacy[i], 0.92f, false), "png",
                    new File(dir, "ic_launcher.png"));
            ImageIO.write(render(legacy[i], 0.92f, true), "png",
                    new File(dir, "ic_launcher_round.png"));
            ImageIO.write(render(adaptive[i], 0.62f, false), "png",
                    new File(dir, "ic_launcher_foreground.png"));
        }
        File nodpi = new File(RES, "drawable-nodpi");
        nodpi.mkdirs();
        ImageIO.write(render(192, 0.92f, false), "png", new File(nodpi, "app_icon.png"));
        System.out.println("done");
    }

    /** @param size 输出边长；@param fill 内容占画布的比例；@param round 是否裁圆 */
    static BufferedImage render(int size, float fill, boolean round) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        if (round) {
            g.setClip(new Ellipse2D.Float(0, 0, size, size));
        }

        double bw = BB_X1 - BB_X0, bh = BB_Y1 - BB_Y0;
        double scale = size * fill / Math.max(bw, bh);
        double cx = (BB_X0 + BB_X1) / 2.0, cy = (BB_Y0 + BB_Y1) / 2.0;

        AffineTransform at = new AffineTransform();
        at.translate(size / 2.0, size / 2.0);
        at.scale(scale, scale);
        at.translate(-cx, -cy);
        g.setTransform(at);

        draw(g);

        g.dispose();
        return out;
    }

    static void draw(Graphics2D g) {
        g.setStroke(new BasicStroke(17, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

        // 顶部数字屏
        fillRect(g, 111, 9, 174, 71, 1, NAVY);
        fillRect(g, 128, 27, 141, 36, 0, BLUE);

        // 表冠
        Path2D stem = new Path2D.Double();
        stem.moveTo(151, 80); stem.lineTo(245, 80);
        stem.lineTo(245, 105); stem.lineTo(151, 105); stem.closePath();
        fillStroke(g, stem, BLUE, NAVY, 17);

        // 侧边按钮
        Path2D b1 = new Path2D.Double();
        b1.moveTo(319, 124); b1.lineTo(344, 99); b1.lineTo(395, 149); b1.lineTo(370, 174);
        b1.closePath();
        fillStroke(g, b1, BLUE, NAVY, 12);

        Path2D b2 = new Path2D.Double();
        b2.moveTo(319, 150); b2.lineTo(340, 171); b2.lineTo(319, 192); b2.lineTo(298, 171);
        b2.closePath();
        fillStroke(g, b2, BLUE, NAVY, 11);

        // 外壳 + 表盘
        fillStroke(g, new Ellipse2D.Double(199 - 188, 282 - 188, 376, 376), BLUE, NAVY, 18);
        fillStroke(g, new Ellipse2D.Double(199 - 158, 282 - 158, 316, 316), WHITE, NAVY, 17);

        // 粉色扇区
        Path2D sector = new Path2D.Double();
        sector.moveTo(199, 136);
        sector.append(new Arc2D.Double(199 - 146, 282 - 146, 292, 292, 90, -236.7, Arc2D.OPEN), true);
        sector.lineTo(199, 282);
        sector.closePath();
        fillStroke(g, sector, PINK, NAVY, 17);

        // 指针
        Path2D hand = new Path2D.Double();
        hand.moveTo(199, 136); hand.lineTo(199, 282); hand.lineTo(77, 362);
        g.setColor(NAVY);
        g.setStroke(new BasicStroke(17, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(hand);
    }

    static void fillRect(Graphics2D g, double x, double y, double w, double h, double r, Color c) {
        g.setColor(c);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, r * 2, r * 2));
    }

    static void fillStroke(Graphics2D g, Shape s, Color fill, Color stroke, float width) {
        Stroke old = g.getStroke();
        if (fill != null) {
            g.setColor(fill);
            g.fill(s);
        }
        if (stroke != null) {
            g.setColor(stroke);
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
        }
        g.setStroke(old);
    }
}
