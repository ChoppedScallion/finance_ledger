package com.finance.ui.swing;

import javax.swing.*;
import java.awt.*;
import com.finance.entity.*;
import java.math.BigDecimal;
import java.time.*;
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
                return names[i].equals("约定金额") ? BigDecimal.class : Object.class;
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
            String s=amount?money((BigDecimal)v):v==null?"—":v.toString();
            Color fg="已结单".equals(s)?PLUS:("已拒单".equals(s)||"已取消".equals(s))?MINUS:
                    "处理中".equals(s)?ACCENT:INK;
            JLabel l=label(s,13,fg,amount);
            if (amount) {
                int size=13, available=t.getColumnModel().getColumn(c).getWidth()-18;
                while(size>10 && l.getFontMetrics(l.getFont()).stringWidth(s)>available)
                    l.setFont(font(--size,true));
            }
            l.setToolTipText(s.startsWith("<") ? " "+s : s);
            l.setOpaque(true);
            l.setBackground(selected?SOFT:PAPER);
            l.setHorizontalAlignment(numeric(names[c])?SwingConstants.RIGHT:SwingConstants.LEFT);
            l.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,BG),BorderFactory.createEmptyBorder(0,9,0,9)));
            return l;
        };
        for(int i=0;i<names.length;i++) table.getColumnModel().getColumn(i).setCellRenderer(cells);
        JScrollPane scroll=new JScrollPane(table,ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setColumnHeaderView(table.getTableHeader());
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
    private static boolean numeric(String n) { return n.matches(".*(金额|数量|结单率)"); }
    void widths(int... sizes) {
        for (int i=0;i<sizes.length;i++) table.getColumnModel().getColumn(i).setPreferredWidth(sizes[i]);
    }
    void clear() {
        table.clearSelection();
        // 清空模型前也要清除旧的选区锚点，避免筛选后排序器继续换算已删除的行。
        table.getSelectionModel().setAnchorSelectionIndex(-1);
        table.getSelectionModel().setLeadSelectionIndex(-1);
        model.setRowCount(0);
        items.clear();
        cards.show(body,"empty");
    }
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
    void onSelect(Runnable action) {
        table.getSelectionModel().addListSelectionListener(e->{ if (!e.getValueIsAdjusting()) action.run(); });
    }
    boolean hasSelection() { return table.getSelectedRow()>=0; }
    void select(String id) {
        int row=items.indexOf(id);
        if (row<0) return;
        int view=table.convertRowIndexToView(row);
        table.setRowSelectionInterval(view,view);
        table.scrollRectToVisible(table.getCellRect(view,0,true));
    }
}
