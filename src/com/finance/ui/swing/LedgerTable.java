package com.finance.ui.swing;

import javax.swing.*;
import java.awt.*;
import com.finance.entity.*;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import static com.finance.ui.swing.Theme.*;
import java.awt.event.*;
import java.util.ArrayList;
import javax.swing.table.*;

/** 视图行与模型行只在这里转换，排序后仍按实体执行操作。 */
final class LedgerTable<T> extends JPanel {
    private final DefaultTableModel model;
    private final JTable table;
    private final List<T> items = new ArrayList<>();
    private final JLabel empty = sub("暂无记录");
    private final CardLayout cards = new CardLayout();
    private final JPanel body = panel(cards);

    LedgerTable(String... names) {
        super(new BorderLayout());
        setOpaque(false);
        model = new DefaultTableModel(names,0) {
            public boolean isCellEditable(int r,int c) { return false; }
            public Class<?> getColumnClass(int i) {
                return getRowCount()>0 && getValueAt(0,i)!=null ? getValueAt(0,i).getClass():String.class;
            }
        };
        table=new JTable(model);
        table.setAutoCreateRowSorter(true);
        table.setShowGrid(false);
        table.setRowHeight(38);
        table.setFillsViewportHeight(true);
        table.setIntercellSpacing(new Dimension(0,0));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(new Dimension(0,34));
        TableCellRenderer nativeHeader=table.getTableHeader().getDefaultRenderer();
        table.getTableHeader().setDefaultRenderer((t,v,sel,focus,r,c)->{
            JLabel l=(JLabel)nativeHeader.getTableCellRendererComponent(t,v,sel,focus,r,c);
            l.setOpaque(true);
            l.setBackground(BG);
            l.setForeground(MUTED);
            l.setFont(font(12,true));
            l.setHorizontalAlignment(numeric(names[c])?SwingConstants.RIGHT:SwingConstants.LEFT);
            return pad(l,0,9);
        });
        TableCellRenderer cells=(t,v,selected,focus,r,c)->{
            boolean amount=v instanceof BigDecimal;
            boolean signed="收支金额".equals(names[c]);
            String s=amount?money((BigDecimal)v):v==null?"—":v.toString();
            if(signed && amount && ((BigDecimal)v).signum()>0) s="+"+s;
            Color fg=INK;
            if(signed && amount) fg=((BigDecimal)v).signum()<0?MINUS:PLUS;
            if("已作废".equals(s) || "偏低".equals(s)) fg=MINUS;
            if("已生效".equals(s)) fg=PLUS;
            JLabel l=label(s,13,fg,amount);
            if (amount) {
                int size=13, available=t.getColumnModel().getColumn(c).getWidth()-18;
                while(size>10 && l.getFontMetrics(l.getFont()).stringWidth(s)>available)
                    l.setFont(font(--size,true));
            }
            l.setToolTipText(s);
            l.setOpaque(true);
            l.setBackground(selected?SOFT:PAPER);
            l.setHorizontalAlignment(numeric(names[c])?SwingConstants.RIGHT:SwingConstants.LEFT);
            l.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,BG),BorderFactory.createEmptyBorder(0,9,0,9)));
            return l;
        };
        for(int i=0;i<names.length;i++) table.getColumnModel().getColumn(i).setCellRenderer(cells);
        JScrollPane scroll=new JScrollPane(table,ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().setBackground(PAPER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setViewportBorder(null);
        empty.setHorizontalAlignment(SwingConstants.CENTER);
        body.add(scroll,"table");
        body.add(empty,"empty");
        add(body);
        setPreferredSize(new Dimension(300,194));
        setMinimumSize(new Dimension(120,110));
    }
    private static boolean numeric(String n) { return n.matches(".*(金额|余额|收入|支出|净额|占比)"); }
    void widths(int... sizes) {
        for (int i=0;i<sizes.length;i++) table.getColumnModel().getColumn(i).setPreferredWidth(sizes[i]);
    }
    void clear() { table.clearSelection(); model.setRowCount(0); items.clear(); cards.show(body,"empty"); }
    void addRow(T item,Object... values) {
        items.add(item);
        model.addRow(values);
        if(items.size()==1) cards.show(body,"table");
    }
    T selected() {
        int view=table.getSelectedRow();
        if(view<0) throw new com.finance.exception.BizException("请先选择一条记录");
        return items.get(table.convertRowIndexToModel(view));
    }
    void onOpen(Runnable action) {
        table.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                if(e.getClickCount()==2 && table.rowAtPoint(e.getPoint())>=0) attempt(table,action);
            }
        });
    }
    static LedgerTable<Bill> bills() {
        LedgerTable<Bill> list=new LedgerTable<>("单号","发生时间","分类","往来方","账户","收支金额","状态");
        list.widths(87,152,105,132,118,130,79);
        list.table.getColumnModel().getColumn(1).setMinWidth(143);
        list.table.getColumnModel().getColumn(5).setMinWidth(120);
        list.onOpen(()->details(list,list.selected()));
        return list;
    }
    static void showBills(LedgerTable<Bill> list,List<Bill> bills,int limit) {
        list.clear();
        for(int i=bills.size()-1; i>=Math.max(0,bills.size()-limit); i--) {
            Bill b=bills.get(i);
            list.addRow(b,b.getId(),TIME.format(b.getOccurredAt()),b.getCategoryName(),b.getPartner(),b.getAccountName(),
                    b.getDirection()==Direction.INCOME?b.getAmount():b.getAmount().negate(),b.getStatus().getLabel());
        }
    }
    static void details(Component p,Bill b) {
        JTextArea text=new JTextArea(b.getId()+"    "+b.getStatus().getLabel()+"    "+TIME.format(b.getOccurredAt())
                +"\n"+b.getDirection().getLabel()+"   ¥ "+money(b.getAmount())+"    "+b.getCategoryName()
                +"\n往来方    "+b.getPartner()+"\n账户       "+b.getAccountName()
                +"\n入账后余额    "+money(b.getBalanceAfter())+"\n录入人    "+b.getCreatedBy()+"\n备注       "+b.getRemark(),10,29);
        text.setLineWrap(true);
        text.setEditable(false);
        text.setCaretPosition(0);
        JScrollPane scroll=new JScrollPane(text);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        JOptionPane.showMessageDialog(p,scroll,"单据详情",JOptionPane.PLAIN_MESSAGE);
    }
}
