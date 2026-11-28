package net.terraarch.proposals;

import java.io.File;

import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.preferences.InstanceScope;

import net.terraarch.TerraArchActivator;
import net.terraarch.assist.CompletionEngine;
import net.terraarch.assist.ProjectSymbols;
import net.terraarch.assist.TofuSchemaSource;
import net.terraarch.preferences.TerraPreferences;

/** Holds the one completion engine and the provider schema source of the plugin. */
public final class AssistService {

	private static final ILog logger = Platform.getLog(AssistService.class);

	private static TofuSchemaSource schemas;
	private static CompletionEngine engine;

	private AssistService() {
	}

	public static synchronized TofuSchemaSource schemas() {
		if (schemas == null) {
			File cache = null;
			try {
				cache = new File(TerraArchActivator.getDefault().getStateLocation().toFile(), "schema-cache");
			} catch (Throwable t) {
				logger.warn("no state folder for the schema cache: " + t);
			}
			schemas = new TofuSchemaSource(cache, AssistService::cliPreference, 180);
		}
		return schemas;
	}

	public static synchronized CompletionEngine engine() {
		if (engine == null) {
			engine = new CompletionEngine(schemas());
		}
		return engine;
	}

	public static String cliPreference() {
		try {
			return InstanceScope.INSTANCE.getNode(TerraArchActivator.PLUGIN_ID).get(TerraPreferences.KEY_ASSIST_CLI, "");
		} catch (Throwable t) {
			return "";
		}
	}

	public static boolean autoActivate() {
		try {
			return InstanceScope.INSTANCE.getNode(TerraArchActivator.PLUGIN_ID).getBoolean(TerraPreferences.KEY_ASSIST_AUTO, true);
		} catch (Throwable t) {
			return true;
		}
	}

	/**
	 * Called when a file is opened: reads the other files of the folder once and, when the project
	 * is initialized, starts the provider schema load in the background. Never runs "init".
	 */
	public static void warm(final File folder) {
		if (folder == null) {
			return;
		}
		Thread t = new Thread(() -> {
			try {
				ProjectSymbols.load(folder, null, null);
				schemas().prefetch(folder);
			} catch (Throwable e) {
				logger.warn("assist warm up failed: " + e);
			}
		}, "TerraArch-assist-warm");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		t.start();
	}
}
