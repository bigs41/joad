using System;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace EchoLoad
{
    static class Program
    {
        [DllImport("psapi.dll", SetLastError = true)]
        private static extern bool EmptyWorkingSet(IntPtr process);

        [STAThread]
        static void Main(string[] args)
        {
            try
            {
                string baseDir = AppDomain.CurrentDomain.BaseDirectory;
                string appDir = baseDir;

                // A root-level launcher is also produced by build-exe.bat. In that
                // layout the complete application is under dist\EchoLoad.
                if (!IsApplicationDirectory(appDir))
                {
                    string bundledDir = Path.Combine(baseDir, "dist", "EchoLoad");
                    if (IsApplicationDirectory(bundledDir)) appDir = bundledDir;
                }
                
                // 1. Check local bundled runtime / jre first
                string javaPath = Path.Combine(appDir, "jre", "bin", "javaw.exe");
                if (!File.Exists(javaPath)) javaPath = Path.Combine(appDir, "runtime", "bin", "javaw.exe");

                // 2. Check parent folder runtime
                if (!File.Exists(javaPath))
                {
                    string parent = Directory.GetParent(appDir) != null ? Directory.GetParent(appDir).FullName : null;
                    if (parent != null)
                    {
                        string pJre = Path.Combine(parent, "jre", "bin", "javaw.exe");
                        if (File.Exists(pJre)) javaPath = pJre;
                        string pRuntime = Path.Combine(parent, "runtime", "bin", "javaw.exe");
                        if (File.Exists(pRuntime)) javaPath = pRuntime;
                    }
                }

                // 3. Known JDK 17+ locations on this system
                if (!File.Exists(javaPath))
                {
                    string chat2db = @"C:\Program Files\Chat2DB Community\runtime\bin\javaw.exe";
                    if (File.Exists(chat2db)) javaPath = chat2db;
                }

                // 4. Check user/system environment JAVA_HOME (only if version >= 11/17)
                if (!File.Exists(javaPath))
                {
                    string jhome = Environment.GetEnvironmentVariable("JAVA_HOME");
                    if (!string.IsNullOrEmpty(jhome))
                    {
                        string candidate = Path.Combine(jhome, "bin", "javaw.exe");
                        if (File.Exists(candidate) && !jhome.Contains("1.8") && !jhome.Contains("jre7") && !jhome.Contains("jre8"))
                        {
                            javaPath = candidate;
                        }
                    }
                }

                if (!File.Exists(javaPath))
                {
                    MessageBox.Show(
                        "EchoLoad could not find a Java 17+ runtime.\n\n" +
                        "Place a Java 17+ runtime in a 'jre' or 'runtime' folder beside the application,\n" +
                        "or install JDK 17+ and set JAVA_HOME.",
                        "EchoLoad - Java 17 Required",
                        MessageBoxButtons.OK,
                        MessageBoxIcon.Warning
                    );
                    return;
                }

                string mainJar = Path.Combine(appDir, "loadtest-gui-1.0.0.jar");
                string libDir = Path.Combine(appDir, "lib");
                string classpath = "\"" + mainJar + ";" + Path.Combine(libDir, "*") + "\"";

                string jvmOptions = "--add-opens=java.base/java.lang=ALL-UNNAMED " +
                                   "--add-opens=java.base/java.util=ALL-UNNAMED " +
                                   "--add-opens=java.base/java.text=ALL-UNNAMED " +
                                   "--add-opens=java.desktop/java.awt=ALL-UNNAMED " +
                                   "-Dfile.encoding=UTF-8";

                string markerPath = Path.Combine(Path.GetTempPath(), "EchoLoad-idle-" + Process.GetCurrentProcess().Id + ".flag");
                string arguments = string.Format("{0} -DechoLoad.idleMarker=\"{1}\" -cp {2} com.loadtest.gui.Launcher", jvmOptions, markerPath, classpath);

                ProcessStartInfo psi = new ProcessStartInfo
                {
                    FileName = javaPath,
                    Arguments = arguments,
                    WorkingDirectory = appDir,
                    UseShellExecute = false,
                    CreateNoWindow = true
                };

                using (Process javaProcess = Process.Start(psi))
                {
                    if (javaProcess == null) return;
                    DateTime nextTrim = DateTime.MinValue;
                    while (!javaProcess.WaitForExit(5000))
                    {
                        if (File.Exists(markerPath) && DateTime.UtcNow >= nextTrim)
                        {
                            try { EmptyWorkingSet(javaProcess.Handle); } catch { }
                            nextTrim = DateTime.UtcNow.AddSeconds(30);
                        }
                    }
                }
                try { if (File.Exists(markerPath)) File.Delete(markerPath); } catch { }
            }
            catch (Exception ex)
            {
                MessageBox.Show("Failed to launch EchoLoad:\n" + ex.Message, "EchoLoad Error", MessageBoxButtons.OK, MessageBoxIcon.Error);
            }
        }

        private static bool IsApplicationDirectory(string directory)
        {
            return File.Exists(Path.Combine(directory, "loadtest-gui-1.0.0.jar"))
                && Directory.Exists(Path.Combine(directory, "lib"));
        }
    }
}
