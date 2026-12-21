package com.finance.ui.swing;

import com.finance.entity.Bill;
import com.finance.entity.Direction;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import static com.finance.ui.swing.Theme.*;

/** 只展示已经成功写入的单据，关闭和继续都不会再次提交。 */
final class BillReceipt extends JDialog {
    private boolean another;

    BillReceipt(Window owner, Bill bill) {
        super(owner, "记账成功", ModalityType.APPLICATION_MODAL);
        setUndecorated(true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        boolean income = bill.getDirection() == Direction.INCOME;
        JLabel state = label(income ? "收入已入账" : "支出已入账", 16, INK, true);
        state.setHorizontalAlignment(SwingConstants.CENTER);
        state.setIcon(new Icon() {
            public int getIconHeight() { return 26; }
            public int getIconWidth() { return 26; }
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D a = pen(g);
                a.translate(x,y);
                a.setColor(MINT);
                a.fillOval(0,0,26,26);
                a.setColor(PLUS);
                a.setStroke(new BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                a.drawPolyline(new int[]{7,11,19}, new int[]{13,17,9},3);
                a.dispose();
            }
        });
        state.setIconTextGap(8);
        JLabel amount = label((income ? "+¥ " : "−¥ ") + money(bill.getAmount()),
                30, income ? PLUS : MINUS, true);
        amount.setHorizontalAlignment(SwingConstants.CENTER);
        JPanel summary = stack(8, state, amount);
        JPanel facts = stack(12, detail("单据编号", bill.getId()),
                detail("公司账户", bill.getAccountName()),
                detail("收支分类", bill.getCategoryName()),
                detail("往来方", bill.getPartner()),
                detail("入账后余额", "¥ " + money(bill.getBalanceAfter())));
        facts.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1,0,0,0,LINE),
                BorderFactory.createEmptyBorder(16,0,2,0)));
        JButton done = button("完成", ACCENT, this::dispose);
        JButton again = button("继续记账", null, () -> {
            another = true;
            dispose();
        });
        JPanel sheet = pad(new JPanel(new BorderLayout(0,20)),24,28);
        sheet.setBackground(PAPER);
        sheet.add(summary, BorderLayout.NORTH);
        sheet.add(facts);
        sheet.add(row(again, done), BorderLayout.SOUTH);
        setContentPane(sheet);
        getRootPane().setDefaultButton(done);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setSize(404, getHeight());
        setLocationRelativeTo(owner);
        if (getGraphicsConfiguration().getDevice().isWindowTranslucencySupported(
                GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT)) {
            setShape(new RoundRectangle2D.Double(0,0,getWidth(),getHeight(),30,30));
        }
    }

    private static JPanel detail(String name, String value) {
        JLabel text = label(value,14,INK,true);
        text.setHorizontalAlignment(SwingConstants.RIGHT);
        text.setToolTipText(value);
        text.setPreferredSize(new Dimension(238,22));
        text.setMinimumSize(new Dimension(0,22));
        JPanel line = panel(new BorderLayout(14,0));
        line.add(sub(name), BorderLayout.WEST);
        line.add(text);
        return line;
    }

    static boolean showFor(Component parent, Bill bill) {
        Window window = SwingUtilities.getWindowAncestor(parent);
        JRootPane root = SwingUtilities.getRootPane(parent);
        Component previous = root.getGlassPane();
        boolean visible = previous.isVisible();
        JComponent shade = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(new Color(17,25,53,78));
                g.fillRect(0,0,getWidth(),getHeight());
            }
        };
        BillReceipt receipt = new BillReceipt(window, bill);
        root.setGlassPane(shade);
        shade.setVisible(true);
        try {
            receipt.setVisible(true);
            return receipt.another;
        } finally {
            root.setGlassPane(previous);
            previous.setVisible(visible);
        }
    }
}
