package com.finance.util;

import com.finance.entity.*;
import com.finance.service.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

/** A4 比例的离线图片报表。每次只渲染一页，完整写完后再发布整组图片。 */
public final class PngReportExporter {
    private static final int W=800, H=1132, LEFT=44, RIGHT=W-LEFT, LIMIT=1050;
    private static final Color INK=new Color(0x192644), TEXT=new Color(0x475772),
            LIGHT=new Color(0xF1F5FA), LINE=new Color(0xDDE4EF), BLUE=new Color(0x484DD5),
            GREEN=new Color(0x008A79), WHITE=Color.WHITE;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm");
    private static final String FAMILY=new Font("Microsoft YaHei UI",Font.PLAIN,12).canDisplay('单')
            ?"Microsoft YaHei UI":Font.DIALOG;
    private final OrderReport report;
    private final Path folder;
    private BufferedImage image;
    private Graphics2D g;
    private int page,y;

    private PngReportExporter(OrderReport report,Path folder) {
        this.report=report;
        this.folder=folder;
    }

    public static List<Path> write(OrderReport report,Path directory) throws IOException {
        Path dir=Files.createDirectories(directory.toAbsolutePath().normalize());
        String prefix="订单报表_"+report.range.first+"_"+report.range.last+"_"
                +DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS").format(report.createdAt);
        Path temp=Files.createTempDirectory(dir,".png-");
        PngReportExporter writer=new PngReportExporter(report,temp);
        try {
            writer.render();
            Path dest=dir.resolve(prefix);
            for(int n=2; Files.exists(dest); n++) dest=dir.resolve(prefix+"_"+n);
            Files.move(temp,dest);
            List<Path> pages=new ArrayList<>();
            for(int i=1;i<=writer.page;i++) pages.add(dest.resolve(fileName(i)));
            return List.copyOf(pages);
        } finally {
            if(writer.g!=null) writer.g.dispose();
            if(Files.exists(temp)) {
                for(int i=1;i<=writer.page;i++) Files.deleteIfExists(temp.resolve(fileName(i)));
                Files.deleteIfExists(temp);
            }
        }
    }

    private static String fileName(int page) { return String.format(Locale.ROOT,"订单报表_%03d.png",page); }
    private static String money(BigDecimal value) {
        return value==null?"—":String.format(Locale.ROOT,"%,.2f",value);
    }
    private void box(int x,int y,int w,int h,int radius,Color color) {
        g.setColor(color);
        g.fillRoundRect(x,y,w,h,radius,radius);
    }
    private void text(Object value,int x,int base,int width,int size,boolean bold,Color color,boolean right) {
        String s=String.valueOf(value).replace('\n',' ').replace('\r',' ');
        do {
            g.setFont(new Font(FAMILY,bold?Font.BOLD:Font.PLAIN,size--));
        } while(size>=10 && g.getFontMetrics().stringWidth(s)>width);
        FontMetrics fm=g.getFontMetrics();
        if(fm.stringWidth(s)>width) {
            int end=0;
            while(end<s.length()) {
                int next=s.offsetByCodePoints(end,1);
                if(fm.stringWidth(s.substring(0,next)+"…")>width) break;
                end=next;
            }
            s=s.substring(0,end)+"…";
        }
        g.setColor(color);
        g.drawString(s,right?x+width-fm.stringWidth(s):x,base);
    }
    private void section(String name,int x,int base) {
        box(x,base-13,4,15,4,BLUE);
        text(name,x+12,base,320,16,true,INK,false);
    }
    private void begin() {
        page++;
        image=new BufferedImage(2*W,2*H,BufferedImage.TYPE_INT_RGB);
        g=image.createGraphics();
        g.scale(2,2);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        box(0,0,W,H,0,WHITE);
        box(0,0,W,7,0,BLUE);
        for(int i=0;i<3;i++) box(LEFT+7*i,43-i*5,5,7+i*5,2,BLUE);
        text("订单管理系统",LEFT+28,50,200,13,true,BLUE,false);
        text("内部报表     /     "+String.format(Locale.ROOT,"%02d",page),500,50,256,12,true,TEXT,true);
        text("订单运营报表",LEFT,96,330,30,true,INK,false);
        text(report.range.first+"   至   "+report.range.last,410,94,346,15,true,TEXT,true);
        box(LEFT,111,RIGHT-LEFT,1,0,LINE);
        y=131;
    }
    private void finish() throws IOException {
        box(LEFT,1067,RIGHT-LEFT,1,0,LINE);
        text("按下单日期统计，约定总额含取消和拒单，不代表回款。",LEFT,1092,362,11,false,TEXT,false);
        text("制表人  "+report.operator,410,1092,183,11,false,TEXT,true);
        text(DATE.format(report.createdAt),599,1092,157,11,false,TEXT,true);
        g.dispose();
        g=null;
        if(!ImageIO.write(image,"png",folder.resolve(fileName(page)).toFile()))
            throw new IOException("无法写入 PNG");
        image=null;
    }
    private void summary() {
        OrderStats s=report.stats;
        boolean noPrice=s.total==report.missing;
        String[] names={"登记订单","结单率","约定金额合计（元）","已结单约定金额（元）"};
        String[] values={Integer.toString(s.total),s.rate(),noPrice?"—":money(report.total),
                report.rows.stream().noneMatch(v->v.status==OrderStatus.CLOSED && v.amount!=null)?"—":money(report.closed)};
        box(LEFT,y,712,91,16,INK);
        for(int i=0;i<4;i++) {
            int x=LEFT+178*i;
            if(i>0) box(x,y+20,1,51,0,new Color(0x3A4865));
            text(names[i],x+17,y+30,148,12,false,new Color(0xCBD4F0),false);
            text(values[i],x+17,y+67,148,26,true,i==1?new Color(0x7CE3CE):WHITE,false);
        }
        y+=114;
        text("已结单 "+s.closed+" 单    /    处理中含挂起",LEFT,y,320,12,false,TEXT,false);
        text(report.missing==0?"金额单位为人民币元":"有 "+report.missing+" 单未填金额，未计入金额合计",370,y,386,12,false,TEXT,true);
        y+=41;
        section("订单状态",LEFT,y);
        section("订单类型",421,y);
        int line=y+32;
        for(var e:s.states.entrySet()) {
            int n=e.getValue();
            text(e.getKey(),LEFT,line,72,13,false,TEXT,false);
            box(122,line-10,191,9,8,LIGHT);
            if(n>0) box(122,line-10,Math.max(2,(int)Math.round(n*191.0/s.total)),9,8,
                    e.getKey()==OrderStatus.CLOSED?GREEN:BLUE);
            text(n,319,line,56,13,true,INK,true);
            line+=26;
        }
        int[] w={112,72,151};
        cells(421,y+14,w,new String[]{"类型","单数","约定金额（元）"},1,true);
        int ty=y+44;
        for(var e:s.types.entrySet()) {
            boolean missing=report.rows.stream().noneMatch(v->v.type==e.getKey() && v.amount!=null);
            cells(421,ty,w,new Object[]{e.getKey(),e.getValue(),missing?"—":money(report.types.get(e.getKey()))},1,false);
            ty+=30;
        }
        y=Math.max(ty,line)+12;
    }
    private void cells(int x,int top,int[] widths,Object[] values,int numeric,boolean header) {
        for(int i=0;i<widths.length;i++) {
            box(x,header?top:top+29,widths[i],header?30:1,0,header?LIGHT:LINE);
            Color color=header?TEXT:values[i]==OrderStatus.CLOSED?GREEN:INK;
            text(values[i],x+8,top+20,widths[i]-16,12,header||values[i] instanceof OrderStatus,color,i>=numeric);
            x+=widths[i];
        }
    }
    private void table(String name,String[] labels,int[] widths,int numeric,List<Object[]> rows) throws IOException {
        if(rows.isEmpty()) return;
        int i=0;
        // 一页能容纳整张短表时优先整体换页，避免孤立的末行。
        if(rows.size()<=28 && y+60+30*rows.size()>LIMIT && y>650) { finish(); begin(); }
        while(i<rows.size()) {
            if(y+95>LIMIT) {finish();begin();}
            section(name+(i==0?"":"（续）"),LEFT,y+16);
            y+=30;
            cells(LEFT,y,widths,labels,numeric,true);
            y+=30;
            while(i<rows.size() && y+30<=LIMIT) {
                cells(LEFT,y,widths,rows.get(i++),numeric,false);
                y+=30;
            }
            y+=21;
        }
    }
    private void groups(String name,String key,int x,Map<?,OrderStats.Group> groups) {
        section(name,x,y+16);
        int[] widths={111,68,83,73};
        cells(x,y+30,widths,new String[]{key,"总单数","处理中","已结单"},1,true);
        int top=y+60;
        for(var e:groups.entrySet()) {
            OrderStats.Group v=e.getValue();
            cells(x,top,widths,new Object[]{e.getKey(),v.total,v.processing,v.closed},1,false);
            top+=30;
        }
    }

    private void render() throws IOException {
        begin();
        summary();
        if(report.rows.isEmpty()) {
            text("所选期间没有订单",LEFT,y+72,680,17,true,TEXT,false);
        } else {
            List<Object[]> rows=new ArrayList<>();
            int count=Math.max(report.stats.handlers.size(),report.stats.months.size());
            if(count<=6 && !report.stats.handlers.isEmpty()) {
                groups("处理人统计","处理人",LEFT,report.stats.handlers);
                groups("按月统计","下单月份",421,report.stats.months);
                y+=81+30*count;
            } else {
                report.stats.handlers.forEach((k,v)->rows.add(new Object[]{k,v.total,v.processing,v.closed}));
                table("处理人统计",new String[]{"处理人","已指派","处理中（含挂起）","已结单"},new int[]{232,120,210,150},1,rows);
                rows.clear();
                report.stats.months.forEach((k,v)->rows.add(new Object[]{k,v.total,v.processing,v.closed}));
                table("按月统计",new String[]{"下单月份","登记订单","处理中（含挂起）","已结单"},new int[]{232,120,210,150},1,rows);
                rows.clear();
            }
            report.largest.forEach(v->rows.add(new Object[]{v.id,v.customer,v.status,money(v.amount)}));
            table("大额订单排行 · 前十单",new String[]{"订单号","客户","状态","约定金额（元）"},new int[]{120,262,140,190},3,rows);
            rows.clear();
            report.rows.forEach(v->rows.add(new Object[]{v.id,v.customer,v.type,DATE.format(v.orderTime),
                    v.handler.isEmpty()?"—":v.handler,v.status,money(v.amount)}));
            table("订单明细",new String[]{"订单号","客户","类型","下单时间","处理人","状态","约定金额（元）"},
                    new int[]{81,127,81,143,95,71,114},6,rows);
        }
        finish();
    }
}
