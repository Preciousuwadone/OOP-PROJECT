/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package biometricsign.insystem;

import javax.swing.*;
import java.awt.*;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.HashSet;
import java.util.Set;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JOptionPane;
import javax.swing.table.DefaultTableModel;
import java.time.LocalDate;
import java.sql.Date;
import java.sql.Time;
import java.sql.SQLException;
import java.sql.Timestamp;

/**
 *
 * @author Precious Uwadone
 */
public class SupervisorForm extends javax.swing.JFrame {
   
    private int userId;
    private int unitId;
    private int currentUserId;
    private int currentUnitId;
    private int supervisorUnitId;
    private String supervisorUnitName;
    private java.util.Map<String, Integer> shiftLabelToIdMap = new java.util.HashMap<>();
    
    /**
     * Creates new form SupervisorForm
     */
    public SupervisorForm(int userId, String fullName, int unitId) {
        this.supervisorUnitId = unitId;
        this.currentUnitId = unitId;
        this.supervisorUnitName = getUnitNameFromId(unitId);
        initComponents();  
        loadSwapRequests();
        populateDateComboBox();
        loadUnitStaffOverview(unitId);
        loadShiftTemplatesForUnit(supervisorUnitId);
     
    }
  
   public class ComboItem {
    private int id;
    private String label;
    private int userId;
    private String name;
    private int unitId;
    public ComboItem(int id, String label) {
        this.id = id;
        this.label = label;
    }

    public int getId() {
        return id;
    }

    public String toString() {
        return label;
    }
} 
  
   private void populateDateComboBox() {
    jComboBox2.removeAllItems();
    LocalDate today = LocalDate.now();
    for (int i = 0; i < 7; i++) {
        LocalDate date = today.plusDays(i);
        jComboBox2.addItem(date.toString());  // format: yyyy-MM-dd
    }
}
   
   private String getUnitNameFromId(int unitId) {
    String name = "";
    try (Connection conn = DBConnection.getConnection();
         PreparedStatement pst = conn.prepareStatement("SELECT unit_name FROM units WHERE unit_id = ?")) {
        pst.setInt(1, unitId);
        ResultSet rs = pst.executeQuery();
        if (rs.next()) {
            name = rs.getString("unit_name");
        }
    } catch (Exception e) {
        JOptionPane.showMessageDialog(this, "❌ Failed to get unit name: " + e.getMessage());
    }
    return name;
}

  
  private void loadShiftTemplatesForUnit(int unitId) {
    shiftLabelToIdMap.clear();
jComboBox1.removeAllItems();

String sql = "SELECT template_id, shift_name, start_time, end_time FROM shift_templates WHERE unit_id = ?";
try (Connection conn = DBConnection.getConnection();
     PreparedStatement pst = conn.prepareStatement(sql)) {
    pst.setInt(1, unitId);
    ResultSet rs = pst.executeQuery();
    while (rs.next()) {
        int id = rs.getInt("template_id");
        String label = rs.getString("shift_name") + " (" + rs.getString("start_time") + " - " + rs.getString("end_time") + ")";
        shiftLabelToIdMap.put(label, id);
        jComboBox1.addItem(label);
    }
} catch (Exception e) {
    JOptionPane.showMessageDialog(this, "❌ Could not load shift templates: " + e.getMessage());
}
}
  
  private void loadAssignableStaff(LocalDate date, int templateId) {
    DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
    model.setRowCount(0); // clear table first

    String sql = """
        SELECT u.id, u.first_name, u.surname
        FROM users u
        WHERE u.role = 'Supervised Staff'
          AND u.unit = (
              SELECT unit_name FROM units WHERE unit_id = ?
          )
          AND NOT EXISTS (
              SELECT 1 FROM staff_shifts s
              WHERE s.staff_id = u.id AND s.date = ?
          )
    """;

    try (Connection conn = DBConnection.getConnection();
         PreparedStatement pst = conn.prepareStatement(sql)) {

        pst.setInt(1, supervisorUnitId);  // use your actual field from login
        pst.setDate(2, java.sql.Date.valueOf(date));

        ResultSet rs = pst.executeQuery();
        int count = 0;

        while (rs.next()) {
            int staffId = rs.getInt("id");
            String fullName = rs.getString("first_name") + " " + rs.getString("surname");

            model.addRow(new Object[] {
                templateId,
                "",         // shift name (optional, can fill in later)
                "",         // time range (optional)
                fullName,
                staffId
            });

            count++;
        }

        if (count == 0) {
            JOptionPane.showMessageDialog(this, "⚠ No available staff found for that date.");
        }

    } catch (Exception e) {
        e.printStackTrace();
        JOptionPane.showMessageDialog(this, "❌ Error loading staff: " + e.getMessage());
    }
}
  
  private boolean isShiftFull(int templateId, LocalDate date, String unitName) {
    int limit = switch (unitName) {
        case "Maintenance" -> 6;
        case "Cafeteria", "Facility" -> 8;
        case "Security" -> 7;
        default -> Integer.MAX_VALUE;
    };

    String sql = "SELECT COUNT(*) FROM staff_shifts WHERE template_id = ? AND date = ?";
    try (Connection conn = DBConnection.getConnection();
         PreparedStatement pst = conn.prepareStatement(sql)) {
        pst.setInt(1, templateId);
        pst.setDate(2, java.sql.Date.valueOf(date));
        ResultSet rs = pst.executeQuery();
        if (rs.next()) {
            return rs.getInt(1) >= limit;
        }
    } catch (Exception e) {
        JOptionPane.showMessageDialog(this, "❌ Could not check shift capacity: " + e.getMessage());
    }
    return true; // Block by default on error
}
  
private void loadSwapRequests() {
    DefaultTableModel model = (DefaultTableModel) jTable2.getModel();
    model.setRowCount(0);

    try (Connection conn = DBConnection.getConnection()) {
        PreparedStatement pst = conn.prepareStatement("""
    SELECT s.swap_id, 
           u1.first_name AS requester, 
           u2.first_name AS target, 
           ss.date,
           st1.shift_name AS shift_release,
           st2.shift_name AS shift_take,
           s.reason,
           s.status
    FROM shift_swaps s
    JOIN users u1 ON s.requester_id = u1.id
    JOIN users u2 ON s.target_staff_id = u2.id
    JOIN staff_shifts ss ON s.shift_id = ss.shift_id
    JOIN shift_templates st1 ON ss.template_id = st1.template_id
    JOIN shift_templates st2 ON ss.template_id = st2.template_id
    WHERE u1.unit = ? AND u2.unit = ? AND s.status = 'Pending'
""");
        pst.setInt(1, unitId);
        pst.setInt(2, unitId); // 👈 Use directly
        ResultSet rs = pst.executeQuery();

        while (rs.next()) {
            model.addRow(new Object[]{
                rs.getInt("swap_id"),
                rs.getString("requester"),
                rs.getString("target"),
                rs.getDate("date"),
                rs.getString("shift_release"),
                rs.getString("shift_take"),
                rs.getString("reason"),
                rs.getString("status")
            });
        }
    } catch (SQLException ex) {
        JOptionPane.showMessageDialog(this, "Error loading swap requests: " + ex.getMessage());
    }
}

  private void approveSelectedSwap() {
    int selectedRow = jTable2.getSelectedRow();
    if (selectedRow == -1) {
        JOptionPane.showMessageDialog(this, "Please select a request to approve.");
        return;
    }

    int swapId = (int) jTable2.getValueAt(selectedRow, 0);  // assuming swap ID is column 0

    try (Connection con = DBConnection.getConnection()) {
        String sql = "UPDATE shift_swaps SET status = 'Approved', supervisor_approval = true WHERE swap_id = ?";
        PreparedStatement ps = con.prepareStatement(sql);
        ps.setInt(1, swapId);
        int result = ps.executeUpdate();

        if (result > 0) {
            JOptionPane.showMessageDialog(this, "Shift swap approved successfully.");
            loadSwapRequests();// refresh table
        } else {
            JOptionPane.showMessageDialog(this, "Approval failed. Please try again.");
        }

    } catch (Exception e) {
        JOptionPane.showMessageDialog(this, "Error during approval: " + e.getMessage());
        e.printStackTrace();
    }
}
  
  
 private void declineSelectedSwap() {
    int selectedRow = jTable2.getSelectedRow();
    if (selectedRow == -1) {
        JOptionPane.showMessageDialog(this, "Please select a request to decline.");
        return;
    }

    int swapId = (int) jTable2.getValueAt(selectedRow, 0);  // assuming swap ID is in column 0

    try (Connection con = DBConnection.getConnection()) {
        String sql = "UPDATE shift_swaps SET status = 'Declined', supervisor_approval = false WHERE swap_id = ?";
        PreparedStatement ps = con.prepareStatement(sql);
        ps.setInt(1, swapId);
        int result = ps.executeUpdate();

        if (result > 0) {
            JOptionPane.showMessageDialog(this, "Shift swap declined.");
             loadSwapRequests(); // refresh table
        } else {
            JOptionPane.showMessageDialog(this, "Decline failed. Please try again.");
        }

    } catch (Exception e) {
        JOptionPane.showMessageDialog(this, "Error during decline: " + e.getMessage());
        e.printStackTrace();
    }
}
  
  private String buildFilterCondition() {
    if (jRadioButton4.isSelected()) {
        return "AND ss.date = CURDATE()";
    } else if (jRadioButton5.isSelected()) {
        return "AND YEARWEEK(ss.date, 1) = YEARWEEK(CURDATE(), 1)";
    } else if (jRadioButton6.isSelected()) {
        return "AND MONTH(ss.date) = MONTH(CURDATE()) AND YEAR(ss.date) = YEAR(CURDATE())";
    } else {
        return "";  // "All" selected
    }
}
 
  private void loadAttendanceReportForUnit(int unitId) {
    try (Connection con = DBConnection.getConnection()) {
        String filter = buildFilterCondition();

        String sql = "SELECT u.id AS staff_id, u.first_name, u.surname, ss.date, ss.sign_in_time, ss.sign_out_time, ss.status " +
                     "FROM staff_shifts ss " +
                     "JOIN users u ON ss.staff_id = u.id " +
                     "WHERE u.unit = ? " + filter + " ORDER BY ss.date DESC";

        PreparedStatement ps = con.prepareStatement(sql);
        ps.setInt(1, unitId);  // current supervisor's unit ID
        ResultSet rs = ps.executeQuery();

        DefaultTableModel model = (DefaultTableModel) jTable4.getModel();  // replace with your JTable name
        model.setRowCount(0);

        while (rs.next()) {
            int staffId = rs.getInt("staff_id");
            String fullName = rs.getString("first_name") + " " + rs.getString("surname");
            Date date = rs.getDate("date");
            Time signIn = rs.getTime("sign_in_time");
            Time signOut = rs.getTime("sign_out_time");
            String status = rs.getString("status");

            model.addRow(new Object[]{
                staffId,
                fullName,
                date.toString(),
                (signIn != null ? signIn.toString() : "-"),
                (signOut != null ? signOut.toString() : "-"),
                status != null ? status : "-"
            });
        }

    } catch (Exception e) {
        JOptionPane.showMessageDialog(this, "Error loading attendance: " + e.getMessage());
        e.printStackTrace();
    }
}
  
  
  
  
  
  
  
  
 private void loadUnitStaffOverview(int unitId) {
    DefaultTableModel model = (DefaultTableModel) jTable5.getModel(); // replace with your actual table variable
    model.setRowCount(0);

    String sql = """
        SELECT u.id AS staff_id, 
               CONCAT(u.first_name, ' ', u.surname) AS name, 
               u.role,
               t.shift_name AS current_shift, 
               s.date AS last_shift_date, 
               s.status AS last_status
        FROM users u
        LEFT JOIN (
            SELECT s1.*
            FROM staff_shifts s1
            WHERE s1.date = (
                SELECT MAX(s2.date)
                FROM staff_shifts s2
                WHERE s2.staff_id = s1.staff_id
            )
        ) s ON u.id = s.staff_id
        LEFT JOIN shift_templates t ON s.template_id = t.template_id
        WHERE u.unit = ?
        ORDER BY u.first_name ASC
        """;

    try (Connection conn = DBConnection.getConnection();
         PreparedStatement pst = conn.prepareStatement(sql)) {

        pst.setInt(1, unitId);
        ResultSet rs = pst.executeQuery();

        while (rs.next()) {
            model.addRow(new Object[]{
                rs.getInt("staff_id"),
                rs.getString("name"),
                rs.getString("role"),
                rs.getString("current_shift") != null ? rs.getString("current_shift") : "—",
                rs.getDate("last_shift_date") != null ? rs.getDate("last_shift_date") : "—",
                rs.getString("last_status") != null ? rs.getString("last_status") : "—"
            });
        }

    } catch (Exception e) {
        e.printStackTrace();
        JOptionPane.showMessageDialog(this, "❌ Failed to load unit staff overview.");
    }
}
 
    private void loadAvailableStaffForShift(LocalDate date, int templateId) {
    DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
    model.setRowCount(0);

    String sql = """
        SELECT 
            CONCAT(u.first_name, ' ', u.surname) AS staff_name,
            u.id AS staff_id
        FROM users u
        WHERE u.role = 'Supervised Staff'
          AND u.unit = (
              SELECT unit_name FROM units WHERE unit_id = ?
          )
          AND NOT EXISTS (
              SELECT 1 FROM staff_shifts s
              WHERE s.staff_id = u.id AND s.date = ?
          )
    """;

    try (Connection conn = DBConnection.getConnection();
         PreparedStatement pst = conn.prepareStatement(sql)) {

        pst.setInt(1, supervisorUnitId);
        pst.setDate(2, java.sql.Date.valueOf(date));
        ResultSet rs = pst.executeQuery();

        while (rs.next()) {
            model.addRow(new Object[]{
                templateId,
                jComboBox1.getSelectedItem(), // shift name
                "", // optional time range
                rs.getString("staff_name"),
                rs.getInt("staff_id")
            });
        }

        if (model.getRowCount() == 0) {
            JOptionPane.showMessageDialog(this, "⚠ No available staff for this shift and date.");
        }

    } catch (Exception e) {
        e.printStackTrace();
        JOptionPane.showMessageDialog(this, "❌ Failed to load staff: " + e.getMessage());
    }
}





private void loadRosterTable() {
    DefaultTableModel model = (DefaultTableModel) jTable1.getModel();
    model.setRowCount(0);

    String baseSql = """
        SELECT 
            u.id AS staff_id,
            CONCAT(u.first_name, ' ', u.surname) AS name,
            st.shift_name,
            CONCAT(st.start_time, ' - ', st.end_time) AS time_range,
            ss.date,
            ss.status
        FROM staff_shifts ss
        JOIN users u ON ss.staff_id = u.id
        JOIN shift_templates st ON ss.template_id = st.template_id
        WHERE st.unit_id = ?
    """;

    // Add date filter
    if (jRadioButton1.isSelected()) {
        baseSql += " AND ss.date = CURDATE()";
    } else if (jRadioButton2.isSelected()) {
        baseSql += " AND WEEK(ss.date) = WEEK(CURDATE()) AND YEAR(ss.date) = YEAR(CURDATE())";
    }

    baseSql += " ORDER BY ss.date DESC";

    try (Connection conn = DBConnection.getConnection();
         PreparedStatement pst = conn.prepareStatement(baseSql)) {

        pst.setInt(1, unitId);
        ResultSet rs = pst.executeQuery();

        while (rs.next()) {
            Object[] row = {
                rs.getInt("staff_id"),
                rs.getString("name"),
                rs.getString("shift_name"),
                rs.getString("time_range"),
                rs.getDate("date"),
                rs.getString("status")
            };
            model.addRow(row);
        }

    } catch (Exception e) {
        e.printStackTrace();
        JOptionPane.showMessageDialog(this, "❌ Failed to load roster: " + e.getMessage());
    }
}


private void clearAttendanceFilters() {
    jDateChooser1.setDate(null);
    jDateChooser3.setDate(null);
    jTextField1.setText("");

    // Reset radio buttons (choose default)
    jRadioButton4.setSelected(false);
    jRadioButton5.setSelected(false);
    jRadioButton6.setSelected(false);
    jRadioButton7.setSelected(true); // Optional default

    // Reload unfiltered logs
    loadAttendanceLogsWithFilters();
}

private void loadAttendanceLogsWithFilters() {
    DefaultTableModel model = (DefaultTableModel) jTable4.getModel();
    model.setRowCount(0);

    String baseSql = """
        SELECT 
            u.id AS staff_id,
            CONCAT(u.first_name, ' ', u.surname) AS name,
            ss.date,
            TIME_FORMAT(ss.sign_in_time, '%H:%i') AS sign_in,
            TIME_FORMAT(ss.sign_out_time, '%H:%i') AS sign_out,
            ss.status
        FROM staff_shifts ss
        JOIN users u ON ss.staff_id = u.id
        JOIN shift_templates st ON ss.template_id = st.template_id
        WHERE st.unit_id = ?
    """;

    List<Object> params = new ArrayList<>();
    params.add(unitId);

    // Date filter from JDateChooser
    java.util.Date from = jDateChooser1.getDate();
    java.util.Date to = jDateChooser3.getDate();

    if (from != null && to != null) {
        baseSql += " AND ss.date BETWEEN ? AND ?";
        params.add(new java.sql.Date(from.getTime()));
        params.add(new java.sql.Date(to.getTime()));
    }

    // Search filter
    String keyword = jTextField1.getText().trim();
    if (!keyword.isEmpty()) {
        baseSql += " AND (u.id LIKE ? OR u.first_name LIKE ? OR u.surname LIKE ?)";
        String searchLike = "%" + keyword + "%";
        params.add(searchLike);
        params.add(searchLike);
        params.add(searchLike);
    }

    // Radio filter
    if (jRadioButton4.isSelected()) {
        baseSql += " AND ss.date = CURDATE()";
    } else if (jRadioButton5.isSelected()) {
        baseSql += " AND WEEK(ss.date) = WEEK(CURDATE()) AND YEAR(ss.date) = YEAR(CURDATE())";
    } else if (jRadioButton6.isSelected()) {
        baseSql += " AND MONTH(ss.date) = MONTH(CURDATE()) AND YEAR(ss.date) = YEAR(CURDATE())";
    }

    baseSql += " ORDER BY ss.date DESC";

    try (Connection conn = DBConnection.getConnection();
         PreparedStatement pst = conn.prepareStatement(baseSql)) {

        for (int i = 0; i < params.size(); i++) {
            pst.setObject(i + 1, params.get(i));
        }

        ResultSet rs = pst.executeQuery();
        while (rs.next()) {
            Object[] row = {
                rs.getInt("staff_id"),
                rs.getString("name"),
                rs.getDate("date"),
                rs.getString("sign_in"),
                rs.getString("sign_out"),
                rs.getString("status")
            };
            model.addRow(row);
        }

    } catch (Exception ex) {
        ex.printStackTrace();
        JOptionPane.showMessageDialog(this, "❌ Failed to load attendance logs: " + ex.getMessage());
    }
}

private void exportAttendanceToCSV(JTable table, String filename) {
    JFileChooser fileChooser = new JFileChooser();
    fileChooser.setSelectedFile(new File(filename + ".csv"));

    int userSelection = fileChooser.showSaveDialog(this);
    if (userSelection != JFileChooser.APPROVE_OPTION) return;

    File fileToSave = fileChooser.getSelectedFile();

    try (FileWriter fw = new FileWriter(fileToSave);
         BufferedWriter bw = new BufferedWriter(fw)) {

        // Write header
        for (int i = 0; i < table.getColumnCount(); i++) {
            bw.write(table.getColumnName(i));
            if (i < table.getColumnCount() - 1) bw.write(",");
        }
        bw.newLine();

        // Write rows
        for (int row = 0; row < table.getRowCount(); row++) {
            for (int col = 0; col < table.getColumnCount(); col++) {
                Object cell = table.getValueAt(row, col);
                bw.write(cell != null ? cell.toString() : "");
                if (col < table.getColumnCount() - 1) bw.write(",");
            }
            bw.newLine();
        }

        JOptionPane.showMessageDialog(this, "✅ Report downloaded: " + fileToSave.getName());

        // Optional: auto-open
        Desktop.getDesktop().open(fileToSave);

    } catch (Exception e) {
        e.printStackTrace();
        JOptionPane.showMessageDialog(this, "❌ Failed to export report: " + e.getMessage());
    }
}

private void updateAttendanceSummary() {
    String sql = """
        SELECT
            COUNT(*) AS total_logs,
            SUM(CASE WHEN status = 'Present' AND date = CURDATE() THEN 1 ELSE 0 END) AS present_today,
            SUM(CASE WHEN status = 'Absent' AND date = CURDATE() THEN 1 ELSE 0 END) AS absent_today
        FROM staff_shifts ss
        JOIN shift_templates st ON ss.template_id = st.template_id
        WHERE st.unit_id = ?
    """;

    try (Connection conn = DBConnection.getConnection();
         PreparedStatement pst = conn.prepareStatement(sql)) {

        pst.setInt(1, unitId); // Supervisor's unit
        ResultSet rs = pst.executeQuery();

        if (rs.next()) {
            jLabel6.setText(String.valueOf(rs.getInt("total_logs")));
            jLabel7.setText(String.valueOf(rs.getInt("present_today")));
            jLabel8.setText(String.valueOf(rs.getInt("absent_today")));
        }

    } catch (Exception e) {
        e.printStackTrace();
        jLabel6.setText("Err");
        jLabel7.setText("Err");
        jLabel8.setText("Err");
    }
}

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        buttonGroup1 = new javax.swing.ButtonGroup();
        buttonGroup2 = new javax.swing.ButtonGroup();
        jPanel1 = new javax.swing.JPanel();
        jTabbedPane1 = new javax.swing.JTabbedPane();
        jPanel2 = new javax.swing.JPanel();
        jScrollPane2 = new javax.swing.JScrollPane();
        jTable2 = new javax.swing.JTable();
        jButton1 = new javax.swing.JButton();
        jLabel1 = new javax.swing.JLabel();
        jButton9 = new javax.swing.JButton();
        jScrollPane3 = new javax.swing.JScrollPane();
        jTable3 = new javax.swing.JTable();
        jLabel9 = new javax.swing.JLabel();
        jButton12 = new javax.swing.JButton();
        jButton13 = new javax.swing.JButton();
        jButton10 = new javax.swing.JButton();
        jComboBox1 = new javax.swing.JComboBox<>();
        jComboBox2 = new javax.swing.JComboBox<>();
        jPanel4 = new javax.swing.JPanel();
        jScrollPane4 = new javax.swing.JScrollPane();
        jTable4 = new javax.swing.JTable();
        jDateChooser1 = new com.toedter.calendar.JDateChooser();
        jRadioButton4 = new javax.swing.JRadioButton();
        jRadioButton5 = new javax.swing.JRadioButton();
        jRadioButton6 = new javax.swing.JRadioButton();
        jButton6 = new javax.swing.JButton();
        jButton7 = new javax.swing.JButton();
        jLabel3 = new javax.swing.JLabel();
        jLabel4 = new javax.swing.JLabel();
        jLabel5 = new javax.swing.JLabel();
        jLabel6 = new javax.swing.JLabel();
        jLabel7 = new javax.swing.JLabel();
        jLabel8 = new javax.swing.JLabel();
        jDateChooser3 = new com.toedter.calendar.JDateChooser();
        jButton2 = new javax.swing.JButton();
        jButton11 = new javax.swing.JButton();
        jTextField1 = new javax.swing.JTextField();
        jRadioButton7 = new javax.swing.JRadioButton();
        jPanel3 = new javax.swing.JPanel();
        jScrollPane1 = new javax.swing.JScrollPane();
        jTable1 = new javax.swing.JTable();
        jButton4 = new javax.swing.JButton();
        jButton5 = new javax.swing.JButton();
        jRadioButton1 = new javax.swing.JRadioButton();
        jRadioButton2 = new javax.swing.JRadioButton();
        jRadioButton3 = new javax.swing.JRadioButton();
        jScrollPane5 = new javax.swing.JScrollPane();
        jTable5 = new javax.swing.JTable();
        jButton8 = new javax.swing.JButton();
        jLabel2 = new javax.swing.JLabel();
        jLabel10 = new javax.swing.JLabel();
        jButton3 = new javax.swing.JButton();
        jButton14 = new javax.swing.JButton();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);

        jTabbedPane1.setBackground(new java.awt.Color(255, 255, 255));

        jPanel2.setBackground(new java.awt.Color(0, 0, 102));

        jTable2.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null, null, null, null, null},
                {null, null, null, null, null, null, null, null},
                {null, null, null, null, null, null, null, null},
                {null, null, null, null, null, null, null, null}
            },
            new String [] {
                "Swap ID", "Requester", "Target Staff", "Date", "Shift to Release", "Shift to Take", "Reason", "Status"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.Integer.class, java.lang.String.class, java.lang.String.class, java.lang.Object.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }
        });
        jScrollPane2.setViewportView(jTable2);

        jButton1.setText("Refresh");
        jButton1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton1ActionPerformed(evt);
            }
        });

        jLabel1.setFont(new java.awt.Font("Segoe UI", 1, 12)); // NOI18N
        jLabel1.setForeground(new java.awt.Color(255, 255, 255));
        jLabel1.setText("Shift Swap Request Table");

        jButton9.setText("Refresh");
        jButton9.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton9ActionPerformed(evt);
            }
        });

        jTable3.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null, null},
                {null, null, null, null, null},
                {null, null, null, null, null},
                {null, null, null, null, null}
            },
            new String [] {
                "Template ID", "Shift Name", "Start - End", "Staff Name", "Staff ID"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.Integer.class, java.lang.String.class, java.lang.Object.class, java.lang.String.class, java.lang.Object.class
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }
        });
        jScrollPane3.setViewportView(jTable3);

        jLabel9.setFont(new java.awt.Font("Segoe UI", 1, 12)); // NOI18N
        jLabel9.setForeground(new java.awt.Color(255, 255, 255));
        jLabel9.setText("Assign Shifts");

        jButton12.setText("Approve");
        jButton12.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton12ActionPerformed(evt);
            }
        });

        jButton13.setText("Decline");
        jButton13.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton13ActionPerformed(evt);
            }
        });

        jButton10.setText("Assign Selected");
        jButton10.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton10ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel2Layout = new javax.swing.GroupLayout(jPanel2);
        jPanel2.setLayout(jPanel2Layout);
        jPanel2Layout.setHorizontalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel2Layout.createSequentialGroup()
                        .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(jPanel2Layout.createSequentialGroup()
                                .addGap(32, 32, 32)
                                .addComponent(jLabel1)
                                .addGap(49, 49, 49)
                                .addComponent(jButton1)
                                .addGap(18, 18, 18)
                                .addComponent(jButton12)
                                .addGap(32, 32, 32)
                                .addComponent(jButton13))
                            .addGroup(jPanel2Layout.createSequentialGroup()
                                .addGap(20, 20, 20)
                                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(jScrollPane2, javax.swing.GroupLayout.PREFERRED_SIZE, 729, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addGroup(jPanel2Layout.createSequentialGroup()
                                        .addComponent(jComboBox1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                                        .addGap(18, 18, 18)
                                        .addComponent(jComboBox2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                                        .addGap(78, 78, 78)
                                        .addComponent(jButton9)
                                        .addGap(44, 44, 44)
                                        .addComponent(jButton10))
                                    .addComponent(jLabel9))))
                        .addGap(0, 22, Short.MAX_VALUE))
                    .addGroup(jPanel2Layout.createSequentialGroup()
                        .addContainerGap()
                        .addComponent(jScrollPane3)))
                .addContainerGap())
        );
        jPanel2Layout.setVerticalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addGap(20, 20, 20)
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel1)
                    .addComponent(jButton1)
                    .addComponent(jButton12)
                    .addComponent(jButton13))
                .addGap(18, 18, 18)
                .addComponent(jScrollPane2, javax.swing.GroupLayout.PREFERRED_SIZE, 169, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(20, 20, 20)
                .addComponent(jLabel9)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jButton9)
                    .addComponent(jButton10)
                    .addComponent(jComboBox1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jComboBox2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jScrollPane3, javax.swing.GroupLayout.PREFERRED_SIZE, 253, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(157, Short.MAX_VALUE))
        );

        jTabbedPane1.addTab("Shifts", jPanel2);

        jPanel4.setBackground(new java.awt.Color(0, 0, 102));

        jTable4.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null, null, null},
                {null, null, null, null, null, null},
                {null, null, null, null, null, null},
                {null, null, null, null, null, null}
            },
            new String [] {
                "Staff ID", "Name", "Date", "Sign-In", "Sign-Out", "Status"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.Integer.class, java.lang.String.class, java.lang.Object.class, java.lang.Object.class, java.lang.Object.class, java.lang.String.class
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }
        });
        jScrollPane4.setViewportView(jTable4);

        buttonGroup2.add(jRadioButton4);
        jRadioButton4.setForeground(new java.awt.Color(255, 255, 255));
        jRadioButton4.setText("Today");

        buttonGroup2.add(jRadioButton5);
        jRadioButton5.setForeground(new java.awt.Color(255, 255, 255));
        jRadioButton5.setText("This Week");

        buttonGroup2.add(jRadioButton6);
        jRadioButton6.setForeground(new java.awt.Color(255, 255, 255));
        jRadioButton6.setText("This Month");

        jButton6.setText("Generate Report");
        jButton6.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton6ActionPerformed(evt);
            }
        });

        jButton7.setText("Download Report");
        jButton7.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton7ActionPerformed(evt);
            }
        });

        jLabel3.setForeground(new java.awt.Color(255, 255, 255));
        jLabel3.setText("Total Logs");

        jLabel4.setForeground(new java.awt.Color(255, 255, 255));
        jLabel4.setText("Present Today");

        jLabel5.setForeground(new java.awt.Color(255, 255, 255));
        jLabel5.setText("Absent Today");

        jLabel6.setForeground(new java.awt.Color(255, 255, 255));
        jLabel6.setText("jLabel6");

        jLabel7.setForeground(new java.awt.Color(255, 255, 255));
        jLabel7.setText("jLabel7");

        jLabel8.setForeground(new java.awt.Color(255, 255, 255));
        jLabel8.setText("jLabel8");

        jButton2.setText("Filter");
        jButton2.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton2ActionPerformed(evt);
            }
        });

        jButton11.setText("Clear Filter");
        jButton11.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton11ActionPerformed(evt);
            }
        });

        jTextField1.setText("jTextField1");

        buttonGroup2.add(jRadioButton7);
        jRadioButton7.setForeground(new java.awt.Color(255, 255, 255));
        jRadioButton7.setText("All");

        javax.swing.GroupLayout jPanel4Layout = new javax.swing.GroupLayout(jPanel4);
        jPanel4.setLayout(jPanel4Layout);
        jPanel4Layout.setHorizontalGroup(
            jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel4Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jRadioButton6)
                            .addGroup(jPanel4Layout.createSequentialGroup()
                                .addComponent(jRadioButton5)
                                .addGap(41, 41, 41)
                                .addComponent(jTextField1, javax.swing.GroupLayout.PREFERRED_SIZE, 90, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(18, 18, 18)
                                .addComponent(jDateChooser1, javax.swing.GroupLayout.PREFERRED_SIZE, 46, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(18, 18, 18)
                                .addComponent(jDateChooser3, javax.swing.GroupLayout.PREFERRED_SIZE, 39, javax.swing.GroupLayout.PREFERRED_SIZE))
                            .addComponent(jRadioButton7))
                        .addGap(39, 39, 39)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(jButton2)
                            .addComponent(jButton11)))
                    .addComponent(jRadioButton4))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addComponent(jLabel5)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jLabel8))
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel4Layout.createSequentialGroup()
                        .addComponent(jLabel4)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jLabel7))
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addComponent(jLabel3)
                        .addGap(49, 49, 49)
                        .addComponent(jLabel6)))
                .addGap(109, 109, 109))
            .addGroup(jPanel4Layout.createSequentialGroup()
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addContainerGap()
                        .addComponent(jScrollPane4, javax.swing.GroupLayout.PREFERRED_SIZE, 729, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addGap(119, 119, 119)
                        .addComponent(jButton6)
                        .addGap(154, 154, 154)
                        .addComponent(jButton7)))
                .addContainerGap(42, Short.MAX_VALUE))
        );
        jPanel4Layout.setVerticalGroup(
            jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel4Layout.createSequentialGroup()
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addGap(33, 33, 33)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jRadioButton5)
                            .addComponent(jTextField1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jRadioButton6))
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addContainerGap()
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(jButton2)
                            .addGroup(jPanel4Layout.createSequentialGroup()
                                .addComponent(jRadioButton4)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(jDateChooser1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addComponent(jDateChooser3, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jButton11))
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addGap(14, 14, 14)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel3, javax.swing.GroupLayout.PREFERRED_SIZE, 24, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(jLabel6))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel4)
                            .addComponent(jLabel7))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel5)
                            .addComponent(jLabel8))))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jRadioButton7)
                .addGap(47, 47, 47)
                .addComponent(jScrollPane4, javax.swing.GroupLayout.PREFERRED_SIZE, 337, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jButton6)
                    .addComponent(jButton7))
                .addContainerGap(181, Short.MAX_VALUE))
        );

        jTabbedPane1.addTab("Attendance Logs & Reports", jPanel4);

        jPanel3.setBackground(new java.awt.Color(0, 0, 102));

        jTable1.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null, null, null},
                {null, null, null, null, null, null},
                {null, null, null, null, null, null},
                {null, null, null, null, null, null}
            },
            new String [] {
                "Staff ID", "Name", "Shift Name", "Start - End Time", "Shift Date", "Status"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.Integer.class, java.lang.String.class, java.lang.String.class, java.lang.Object.class, java.lang.Object.class, java.lang.String.class
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }
        });
        jScrollPane1.setViewportView(jTable1);

        jButton4.setText("Upload Roster");
        jButton4.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton4ActionPerformed(evt);
            }
        });

        jButton5.setText("Download Roster");
        jButton5.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton5ActionPerformed(evt);
            }
        });

        buttonGroup1.add(jRadioButton1);
        jRadioButton1.setForeground(new java.awt.Color(255, 255, 255));
        jRadioButton1.setText("Today");

        buttonGroup1.add(jRadioButton2);
        jRadioButton2.setForeground(new java.awt.Color(255, 255, 255));
        jRadioButton2.setText("Weekly");

        buttonGroup1.add(jRadioButton3);
        jRadioButton3.setForeground(new java.awt.Color(255, 255, 255));
        jRadioButton3.setText("All");

        jTable5.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null, null, null},
                {null, null, null, null, null, null},
                {null, null, null, null, null, null},
                {null, null, null, null, null, null}
            },
            new String [] {
                "Staff ID", "Name", "Role", "Current Shift", "Last Shift Date", "Last Status"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.Integer.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.Object.class, java.lang.String.class
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }
        });
        jScrollPane5.setViewportView(jTable5);

        jButton8.setText("Refresh");
        jButton8.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton8ActionPerformed(evt);
            }
        });

        jLabel2.setFont(new java.awt.Font("Segoe UI", 1, 12)); // NOI18N
        jLabel2.setForeground(new java.awt.Color(255, 255, 255));
        jLabel2.setText("Unit Staff Overview");

        jLabel10.setFont(new java.awt.Font("Segoe UI", 1, 12)); // NOI18N
        jLabel10.setForeground(new java.awt.Color(255, 255, 255));
        jLabel10.setText("Roster");

        javax.swing.GroupLayout jPanel3Layout = new javax.swing.GroupLayout(jPanel3);
        jPanel3.setLayout(jPanel3Layout);
        jPanel3Layout.setHorizontalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jScrollPane1)
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addGap(32, 32, 32)
                        .addComponent(jButton4)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 122, Short.MAX_VALUE)
                        .addComponent(jRadioButton1)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                        .addComponent(jRadioButton2)
                        .addGap(18, 18, 18)
                        .addComponent(jRadioButton3)
                        .addGap(85, 85, 85)
                        .addComponent(jButton5)
                        .addGap(121, 121, 121))
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addGap(31, 31, 31)
                        .addComponent(jLabel10)
                        .addGap(0, 0, Short.MAX_VALUE))
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addContainerGap()
                        .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jScrollPane5)
                            .addGroup(jPanel3Layout.createSequentialGroup()
                                .addGap(16, 16, 16)
                                .addComponent(jLabel2)
                                .addGap(36, 36, 36)
                                .addComponent(jButton8)
                                .addGap(0, 0, Short.MAX_VALUE)))))
                .addContainerGap())
        );
        jPanel3Layout.setVerticalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(21, 21, 21)
                .addComponent(jLabel10)
                .addGap(18, 18, 18)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.PREFERRED_SIZE, 152, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(30, 30, 30)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jButton4)
                    .addComponent(jRadioButton1)
                    .addComponent(jRadioButton2)
                    .addComponent(jRadioButton3)
                    .addComponent(jButton5))
                .addGap(30, 30, 30)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel2)
                    .addComponent(jButton8))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jScrollPane5, javax.swing.GroupLayout.PREFERRED_SIZE, 222, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(170, Short.MAX_VALUE))
        );

        jTabbedPane1.addTab("Rosters & Unit Staff Overview", jPanel3);

        jButton3.setText("Reset Password");
        jButton3.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton3ActionPerformed(evt);
            }
        });

        jButton14.setText("Log out");
        jButton14.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton14ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addComponent(jButton3)
                        .addGap(18, 18, 18)
                        .addComponent(jButton14))
                    .addComponent(jTabbedPane1, javax.swing.GroupLayout.PREFERRED_SIZE, 777, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        jPanel1Layout.setVerticalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jButton3)
                    .addComponent(jButton14))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jTabbedPane1, javax.swing.GroupLayout.PREFERRED_SIZE, 752, javax.swing.GroupLayout.PREFERRED_SIZE))
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(jPanel1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(0, 0, Short.MAX_VALUE))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jPanel1, javax.swing.GroupLayout.PREFERRED_SIZE, 744, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void jButton3ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton3ActionPerformed
        ForgotPasswordForm forgot = new ForgotPasswordForm();
        forgot.setVisible(true);// TODO add your handling code here:
    }//GEN-LAST:event_jButton3ActionPerformed

    private void jButton4ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton4ActionPerformed
      JFileChooser fileChooser = new JFileChooser();
int result = fileChooser.showOpenDialog(null);
if (result == JFileChooser.APPROVE_OPTION) {
    File selectedFile = fileChooser.getSelectedFile();
    
    try (BufferedReader reader = new BufferedReader(new FileReader(selectedFile));
         Connection conn = DBConnection.getConnection()) {

        // Get valid template IDs for supervisor's unit
         int supervisorUnitId = this.supervisorUnitId;// set this from login/session
        Set<Integer> validTemplateIds = new HashSet<>();
        String templateQuery = "SELECT template_id FROM shift_templates WHERE unit_id = ?";
        PreparedStatement pst1 = conn.prepareStatement(templateQuery);
        pst1.setInt(1, supervisorUnitId);
        ResultSet rs1 = pst1.executeQuery();
        while (rs1.next()) {
            validTemplateIds.add(rs1.getInt("template_id"));
        }
        rs1.close();
        pst1.close();

        String line;
        while ((line = reader.readLine()) != null) {
            String[] data = line.split(",");
            if (data.length < 3) continue;

            int staffId = Integer.parseInt(data[0].trim());
            String shiftDate = data[1].trim();
            int templateId = Integer.parseInt(data[2].trim());

            if (!validTemplateIds.contains(templateId)) {
                System.out.println("Invalid template_id for unit: " + templateId);
                continue;
            }

            String insertSQL = "INSERT INTO staff_shifts (staff_id, date, template_id, status) VALUES (?, ?, ?, 'Assigned')";
            PreparedStatement pst2 = conn.prepareStatement(insertSQL);
            pst2.setInt(1, staffId);
            pst2.setString(2, shiftDate);
            pst2.setInt(3, templateId);
            pst2.executeUpdate();
            pst2.close();
        }
        
        String infoQuery =
    "SELECT u.email, u.first_name, u.surname, t.shift_name, t.start_time, t.end_time " +
    "FROM users u " +
    "JOIN shift_templates t ON t.template_id = ? " +
    "WHERE u.id = ?";

   String[] data = line.split(",");

int staffId = Integer.parseInt(data[0].trim());
String shiftDate = data[1].trim(); // ✅ declared
int templateId = Integer.parseInt(data[2].trim());

PreparedStatement infoPst = conn.prepareStatement(infoQuery);
infoPst.setInt(1, templateId);
infoPst.setInt(2, staffId);
ResultSet infoRs = infoPst.executeQuery();

if (infoRs.next()) {
    String email = infoRs.getString("email");
    String name = infoRs.getString("first_name") + " " + infoRs.getString("surname");
    String shiftName = infoRs.getString("shift_name");
    String startTime = infoRs.getString("start_time");
    String endTime = infoRs.getString("end_time");

    // Build message
    String message = "Hi " + name + ",\n\n" +
                     "You have been assigned the following shift:\n\n" +
                     "Date: " + shiftDate + "\n" +
                     "Shift: " + shiftName + " (" + startTime + " - " + endTime + ")\n\n" +
                     "Regards,\nPAU Biometric System";

    SendEmail.send(email, "Your Shift Assignment", message);
}

infoRs.close();
infoPst.close();

        JOptionPane.showMessageDialog(null, "Roster uploaded successfully!");

    } catch (Exception ex) {
        ex.printStackTrace();
        JOptionPane.showMessageDialog(null, "Upload failed: " + ex.getMessage());
    }
}// TODO add your handling code here:
    }//GEN-LAST:event_jButton4ActionPerformed

    private void jButton5ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton5ActionPerformed
       JFileChooser fileChooser = new JFileChooser();
if (fileChooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
    File file = fileChooser.getSelectedFile();

    try (Connection conn = DBConnection.getConnection();
         FileWriter csvWriter = new FileWriter(file)) {

        int supervisorUnitId = this.supervisorUnitId;

        String query =
            "SELECT u.id AS staff_id, CONCAT(u.first_name, ' ', u.surname) AS name, " +
            "t.shift_name, t.start_time, t.end_time, s.date, s.status " +
            "FROM staff_shifts s " +
            "JOIN users u ON s.staff_id = u.id " +
            "JOIN shift_templates t ON s.template_id = t.template_id " +
            "WHERE u.unit = ?";

        boolean applyDateFilter = false;
        LocalDate today = LocalDate.now();
        LocalDate endDate = today;

        if (jRadioButton1.isSelected()) {
            query += " AND s.date = ?";
            applyDateFilter = true;
        } else if (jRadioButton2.isSelected()) {
            endDate = today.plusDays(6);
            query += " AND s.date BETWEEN ? AND ?";
            applyDateFilter = true;
        } else if (jRadioButton3.isSelected()) {
    // DO NOTHING → fetch everything 
        }

        PreparedStatement pst = conn.prepareStatement(query);
        int paramIndex = 1;
        pst.setInt(paramIndex++, supervisorUnitId);

        if (applyDateFilter) {
            pst.setDate(paramIndex++, java.sql.Date.valueOf(today));
            if (jRadioButton2.isSelected()) {
                pst.setDate(paramIndex++, java.sql.Date.valueOf(endDate));
            }
        }

        ResultSet rs = pst.executeQuery();

        // Write header
        csvWriter.write("Staff ID,Name,Shift Name,Start Time,End Time,Shift Date,Status\n");

        // Write data rows
        while (rs.next()) {
            csvWriter.write(
                rs.getInt("staff_id") + "," +
                rs.getString("name") + "," +
                rs.getString("shift_name") + "," +
                rs.getString("start_time") + "," +
                rs.getString("end_time") + "," +
                rs.getString("date") + "," +
                rs.getString("status") + "\n"
            );
        }

        rs.close();
        pst.close();
        csvWriter.flush();
        JOptionPane.showMessageDialog(null, "Roster exported successfully!");

    } catch (Exception ex) {
        ex.printStackTrace();
        JOptionPane.showMessageDialog(null, "Export failed: " + ex.getMessage());
    }
}// TODO add your handling code here:
    }//GEN-LAST:event_jButton5ActionPerformed

    private void jButton6ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton6ActionPerformed
      loadAttendanceReportForUnit(currentUnitId) ;// TODO add your handling code here:
    }//GEN-LAST:event_jButton6ActionPerformed

    private void jButton7ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton7ActionPerformed
       exportAttendanceToCSV(jTable4, "Attendance_Report");// TODO add your handling code here:
    }//GEN-LAST:event_jButton7ActionPerformed

    private void jButton8ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton8ActionPerformed
      loadUnitStaffOverview(unitId); // TODO add your handling code here:
    }//GEN-LAST:event_jButton8ActionPerformed

    private void jButton1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton1ActionPerformed
         loadSwapRequests();// TODO add your handling code here:
    }//GEN-LAST:event_jButton1ActionPerformed

    private void jButton10ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton10ActionPerformed
     int selectedRow = jTable3.getSelectedRow();
    if (selectedRow == -1) {
        JOptionPane.showMessageDialog(this, "❗ Please select a row to assign.");
        return;
    }

    // ✅ Get date from jComboBoxDate
    String selectedDateStr = (String) jComboBox2.getSelectedItem();  // Replace with actual date combo box name
    if (selectedDateStr == null || selectedDateStr.trim().isEmpty()) {
        JOptionPane.showMessageDialog(this, "❗ Please select a date.");
        return;
    }

    java.sql.Date sqlDate = java.sql.Date.valueOf(selectedDateStr.trim());  // ✅ This will not be red
    int templateId = (int) jTable3.getValueAt(selectedRow, 0);
    int staffId = (int) jTable3.getValueAt(selectedRow, 4); // ✅ FIXED INDEX

    try (Connection conn = DBConnection.getConnection()) {
        // Check for existing assignment
        String checkSql = "SELECT COUNT(*) FROM staff_shifts WHERE staff_id = ? AND date = ?";
        PreparedStatement check = conn.prepareStatement(checkSql);
        check.setInt(1, staffId);
        check.setDate(2, sqlDate);
        ResultSet rs = check.executeQuery();
        if (rs.next() && rs.getInt(1) > 0) {
            JOptionPane.showMessageDialog(this, "⚠ Staff already has a shift on that date.");
            return;
        }

        String insert = "INSERT INTO staff_shifts (staff_id, date, template_id, status) VALUES (?, ?, ?, 'Scheduled')";
        PreparedStatement pst = conn.prepareStatement(insert);
        pst.setInt(1, staffId);
        pst.setDate(2, sqlDate);
        pst.setInt(3, templateId);
        pst.executeUpdate();

        JOptionPane.showMessageDialog(this, "✅ Shift assigned to staff successfully.");
      
    } catch (Exception e) {
        e.printStackTrace();
        JOptionPane.showMessageDialog(this, "❌ Error assigning shift: " + e.getMessage());
    }// TODO add your handling code here:
    }//GEN-LAST:event_jButton10ActionPerformed

    private void jButton9ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton9ActionPerformed
    String selectedDateStr = (String) jComboBox2.getSelectedItem();
    if (selectedDateStr == null || selectedDateStr.trim().isEmpty()) {
        JOptionPane.showMessageDialog(this, "❗ Please select a date.");
        return;
    }

    // ✅ Parse it safely
    LocalDate date = LocalDate.parse(selectedDateStr.trim());

    // ✅ Get selected shift
    String shiftLabel = (String) jComboBox1.getSelectedItem();  // jComboBox1 = shift
    if (shiftLabel == null || !shiftLabelToIdMap.containsKey(shiftLabel)) {
        JOptionPane.showMessageDialog(this, "❗ Please select a shift.");
        return;
    }

    int templateId = shiftLabelToIdMap.get(shiftLabel);

    // ✅ Now load staff based on date + shift template
    loadAssignableStaff(date, templateId);

 // TODO add your handling code here:
    }//GEN-LAST:event_jButton9ActionPerformed

    private void jButton2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton2ActionPerformed
        loadAttendanceLogsWithFilters(); // TODO add your handling code here:
    }//GEN-LAST:event_jButton2ActionPerformed

    private void jButton11ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton11ActionPerformed
        clearAttendanceFilters();// TODO add your handling code here:
    }//GEN-LAST:event_jButton11ActionPerformed

    private void jButton12ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton12ActionPerformed
    approveSelectedSwap(); // TODO add your handling code here:
    }//GEN-LAST:event_jButton12ActionPerformed

    private void jButton13ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton13ActionPerformed
      declineSelectedSwap(); // TODO add your handling code here:
    }//GEN-LAST:event_jButton13ActionPerformed

    private void jButton14ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton14ActionPerformed
        this.dispose(); // close current dashboard
    new Logout().setVisible(true);// TODO add your handling code here:
    }//GEN-LAST:event_jButton14ActionPerformed

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        /* Set the Nimbus look and feel */
        //<editor-fold defaultstate="collapsed" desc=" Look and feel setting code (optional) ">
        /* If Nimbus (introduced in Java SE 6) is not available, stay with the default look and feel.
         * For details see http://download.oracle.com/javase/tutorial/uiswing/lookandfeel/plaf.html 
         */
        try {
            for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (ClassNotFoundException ex) {
            java.util.logging.Logger.getLogger(SupervisorForm.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        } catch (InstantiationException ex) {
            java.util.logging.Logger.getLogger(SupervisorForm.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        } catch (IllegalAccessException ex) {
            java.util.logging.Logger.getLogger(SupervisorForm.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        } catch (javax.swing.UnsupportedLookAndFeelException ex) {
            java.util.logging.Logger.getLogger(SupervisorForm.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        }
        //</editor-fold>

        /* Create and display the form */
        java.awt.EventQueue.invokeLater(new Runnable() {
            public void run() {
                new SupervisorForm(102, "Test Name",2).setVisible(true);
            }
        });
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.ButtonGroup buttonGroup1;
    private javax.swing.ButtonGroup buttonGroup2;
    private javax.swing.JButton jButton1;
    private javax.swing.JButton jButton10;
    private javax.swing.JButton jButton11;
    private javax.swing.JButton jButton12;
    private javax.swing.JButton jButton13;
    private javax.swing.JButton jButton14;
    private javax.swing.JButton jButton2;
    private javax.swing.JButton jButton3;
    private javax.swing.JButton jButton4;
    private javax.swing.JButton jButton5;
    private javax.swing.JButton jButton6;
    private javax.swing.JButton jButton7;
    private javax.swing.JButton jButton8;
    private javax.swing.JButton jButton9;
    private javax.swing.JComboBox<String> jComboBox1;
    private javax.swing.JComboBox<String> jComboBox2;
    private com.toedter.calendar.JDateChooser jDateChooser1;
    private com.toedter.calendar.JDateChooser jDateChooser3;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel10;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JLabel jLabel3;
    private javax.swing.JLabel jLabel4;
    private javax.swing.JLabel jLabel5;
    private javax.swing.JLabel jLabel6;
    private javax.swing.JLabel jLabel7;
    private javax.swing.JLabel jLabel8;
    private javax.swing.JLabel jLabel9;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JPanel jPanel2;
    private javax.swing.JPanel jPanel3;
    private javax.swing.JPanel jPanel4;
    private javax.swing.JRadioButton jRadioButton1;
    private javax.swing.JRadioButton jRadioButton2;
    private javax.swing.JRadioButton jRadioButton3;
    private javax.swing.JRadioButton jRadioButton4;
    private javax.swing.JRadioButton jRadioButton5;
    private javax.swing.JRadioButton jRadioButton6;
    private javax.swing.JRadioButton jRadioButton7;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JScrollPane jScrollPane3;
    private javax.swing.JScrollPane jScrollPane4;
    private javax.swing.JScrollPane jScrollPane5;
    private javax.swing.JTabbedPane jTabbedPane1;
    private javax.swing.JTable jTable1;
    private javax.swing.JTable jTable2;
    private javax.swing.JTable jTable3;
    private javax.swing.JTable jTable4;
    private javax.swing.JTable jTable5;
    private javax.swing.JTextField jTextField1;
    // End of variables declaration//GEN-END:variables
}
