package com.finance.ui.swing;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import static com.finance.ui.swing.Theme.*;

/** 窗口和导航栏共用一个钱包标志。 */
final class Artwork {
    static List<Image> windowIcons() {
        List<Image> icons = new ArrayList<>();
        for (int size : new int[]{16, 20, 24, 32, 40, 48, 64, 128, 256}) {
            BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            logo(size).paintIcon(null, g, 0, 0);
            g.dispose();
            icons.add(image);
        }
        return icons;
    }

    static Icon logo(int size) {
        return new Icon() {
            public int getIconWidth(){return size;}
            public int getIconHeight(){return size;}
            public void paintIcon(Component c,Graphics g,int x,int y) {
                Graphics2D a=pen(g);
                a.translate(x,y);
                a.scale(size/40d,size/40d);
                a.setPaint(new GradientPaint(0,0,new Color(0x7168FF),32,40,new Color(0x3438C8)));
                a.fillRoundRect(0,0,40,40,11,11);
                a.setColor(new Color(0x7DFFE0));
                a.fillRoundRect(9,7,22,27,5,5);
                a.setColor(PAPER);
                a.fillRoundRect(7,9,22,26,5,5);
                a.setColor(ACCENT);
                a.setStroke(new BasicStroke(2.4f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                a.drawLine(12,15,23,15);
                a.drawPolyline(new int[]{12,16,24},new int[]{24,28,20},3);
                a.dispose();
            }
        };
    }
    static JPanel banner() {
        JPanel p=new JPanel(new BorderLayout()){
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a=pen(g);
                int w=getWidth(),h=getHeight();
                a.clip(new java.awt.geom.RoundRectangle2D.Double(0,0,w,h,28,28));
                a.setPaint(new GradientPaint(0,h,new Color(0x2B2D91),w,0,new Color(0x6662FB)));
                a.fillRect(0,0,w,h);
                a.setColor(new Color(194,220,255,62));
                for(int i=0;i<23;i++){
                    a.draw(new java.awt.geom.CubicCurve2D.Double(w*.28,h+10,w*.67,h*.25+i*4,w*.76,-h*.65+i*7,w+12,h*.38+i*4));
                }
                a.dispose();
            }
        };
        p.setOpaque(false);
        return pad(p,15,19);
    }
}
