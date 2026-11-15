package com.dev.inject;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class InjectorApp {
	private static final String REVISION = "c1";
	private static final int REFRESH_MILLIS = 3000;
	private static final int FRONT_POLL_MILLIS = 400;

	private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Frayd injector");
		thread.setDaemon(true);
		return thread;
	});
	private final JFrame frame = new JFrame("Frayd Injector");
	private final DefaultListModel<Game> games = new DefaultListModel<>();
	private final JList<Game> list = new JList<>(this.games);
	private final JTextField folderField = new JTextField();
	private final JButton injectButton = new JButton("Inject");
	private final JButton uninjectButton = new JButton("Uninject");
	private final JLabel status = new JLabel(" ");
	private final Timer frontPoll = new Timer(FRONT_POLL_MILLIS, event -> pollFront());
	private final Path jar;
	private Path folder = InjectorSettings.folder();
	private volatile long lastFrontPid = -1;
	private boolean busy;

	private InjectorApp(Path jar) {
		this.jar = jar;
	}

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			try {
				UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
			} catch (Exception ignored) {
			}
			try {
				Class.forName("com.sun.tools.attach.VirtualMachine");
			} catch (ClassNotFoundException | LinkageError e) {
				JOptionPane.showMessageDialog(null, "Frayd's injector needs a full Java 21 JDK (not just a Java runtime) to attach to the game.",
						"Frayd Injector", JOptionPane.ERROR_MESSAGE);
				System.exit(1);
			}
			try {
				Path jar = Path.of(InjectorApp.class.getProtectionDomain().getCodeSource().getLocation().toURI());
				new InjectorApp(jar).open();
			} catch (Exception e) {
				JOptionPane.showMessageDialog(null, "Couldn't start: " + e, "Frayd Injector", JOptionPane.ERROR_MESSAGE);
				System.exit(1);
			}
		});
	}

	private void open() {
		FrontApp.start();
		this.list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		this.list.setCellRenderer(new GameRenderer());
		this.list.addListSelectionListener(event -> updateButtons());
		JScrollPane scroll = new JScrollPane(this.list);
		scroll.setPreferredSize(new Dimension(380, 150));

		JLabel revision = new JLabel(REVISION);
		revision.setForeground(Color.GRAY);
		JPanel title = new JPanel(new BorderLayout());
		title.add(new JLabel("Running games"), BorderLayout.WEST);
		title.add(revision, BorderLayout.EAST);
		title.setMaximumSize(new Dimension(Integer.MAX_VALUE, title.getPreferredSize().height));
		JLabel hint = new JLabel(FrontApp.isSupported()
				? "Tip: click into a game's window, then back here, to pick it."
				: " ");
		hint.setFont(hint.getFont().deriveFont(hint.getFont().getSize2D() - 1.0F));

		this.folderField.setEditable(false);
		this.folderField.setText(this.folder.toString());
		JButton change = new JButton("Change...");
		change.addActionListener(event -> chooseFolder());
		JPanel folderRow = new JPanel(new BorderLayout(6, 0));
		folderRow.add(new JLabel("Frayd folder:"), BorderLayout.WEST);
		folderRow.add(this.folderField, BorderLayout.CENTER);
		folderRow.add(change, BorderLayout.EAST);
		folderRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, folderRow.getPreferredSize().height));

		this.injectButton.addActionListener(event -> run(FraydAgent.INJECT));
		this.uninjectButton.addActionListener(event -> run(FraydAgent.UNINJECT));
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
		buttons.add(this.uninjectButton);
		buttons.add(this.injectButton);
		buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, buttons.getPreferredSize().height));

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
		for (Component component : List.of(title, scroll, hint, folderRow, buttons, this.status)) {
			if (component instanceof JComponent swing) {
				swing.setAlignmentX(Component.LEFT_ALIGNMENT);
			}
			content.add(component);
			content.add(Box.createVerticalStrut(6));
		}

		this.frame.setContentPane(content);
		this.frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		this.frame.addWindowFocusListener(new WindowAdapter() {
			@Override
			public void windowLostFocus(WindowEvent event) {
				InjectorApp.this.frontPoll.start();
			}

			@Override
			public void windowGainedFocus(WindowEvent event) {
				InjectorApp.this.frontPoll.stop();
				selectPid(InjectorApp.this.lastFrontPid);
			}
		});
		this.frame.pack();
		this.frame.setLocationRelativeTo(null);
		this.frame.setVisible(true);
		updateButtons();
		refresh();
		new Timer(REFRESH_MILLIS, event -> refresh()).start();
	}

	private void pollFront() {
		this.worker.execute(() -> {
			long pid = FrontApp.pid();
			if (pid > 0 && pid != ProcessHandle.current().pid()) {
				this.lastFrontPid = pid;
			}
		});
	}

	private void selectPid(long pid) {
		for (int i = 0; i < this.games.size(); i++) {
			if (this.games.get(i).pid() == pid) {
				this.list.setSelectedIndex(i);
				return;
			}
		}
	}

	private void refresh() {
		if (this.busy) {
			return;
		}
		this.worker.execute(() -> {
			List<Game> found = Games.find().stream().map(game -> game.withInjected(Games.isInjected(game))).toList();
			SwingUtilities.invokeLater(() -> show(found));
		});
	}

	private void show(List<Game> found) {
		Game selected = this.list.getSelectedValue();
		this.games.clear();
		found.forEach(this.games::addElement);
		if (selected != null) {
			selectPid(selected.pid());
		}
		if (this.list.getSelectedIndex() < 0 && this.games.size() == 1) {
			this.list.setSelectedIndex(0);
		}
		if (this.games.isEmpty() && !this.busy) {
			this.status.setText("No Fabric 1.21.11 game is running.");
		} else if (this.status.getText().startsWith("No Fabric")) {
			this.status.setText(" ");
		}
		updateButtons();
	}

	private void chooseFolder() {
		JFileChooser chooser = new JFileChooser(this.folder.toFile());
		chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		chooser.setDialogTitle("Where should Frayd keep its settings and presets?");
		if (chooser.showOpenDialog(this.frame) == JFileChooser.APPROVE_OPTION) {
			this.folder = chooser.getSelectedFile().toPath();
			this.folderField.setText(this.folder.toString());
			InjectorSettings.setFolder(this.folder);
		}
	}

	private void run(String command) {
		Game game = this.list.getSelectedValue();
		if (game == null || this.busy) {
			return;
		}
		this.busy = true;
		updateButtons();
		this.status.setText(command.equals(FraydAgent.INJECT) ? "Injecting..." : "Uninjecting...");
		Path folder = this.folder;
		this.worker.execute(() -> {
			String result;
			try {
				result = Games.run(game, command, folder, this.jar);
			} catch (Exception e) {
				result = "Failed: " + e.getMessage();
			}
			String message = result;
			SwingUtilities.invokeLater(() -> {
				this.busy = false;
				this.status.setText(message);
				refresh();
			});
		});
	}

	private void updateButtons() {
		Game game = this.list.getSelectedValue();
		this.injectButton.setEnabled(!this.busy && game != null && !game.injected());
		this.uninjectButton.setEnabled(!this.busy && game != null && game.injected());
	}

	private static final class GameRenderer extends DefaultListCellRenderer {
		@Override
		public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focused) {
			Game game = (Game) value;
			String detail = String.join(" · ", List.of(game.instance(), game.version(), "PID " + game.pid()).stream()
					.filter(part -> !part.isEmpty()).toList());
			String text = "<html><b>" + escape(game.player()) + "</b>" + (game.injected() ? " &nbsp;<i>Injected</i>" : "")
					+ "<br><small>" + escape(detail) + "</small></html>";
			return super.getListCellRendererComponent(list, text, index, selected, focused);
		}

		private static String escape(String text) {
			return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		}
	}
}
