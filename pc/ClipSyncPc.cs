using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Win32;

namespace ClipSyncPc
{
    class Program
    {
        [STAThread]
        static void Main()
        {
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Application.Run(new MainForm());
        }
    }

    class State
    {
        public readonly object Lock = new object();
        public string ServerText = "";
        public long Seq = 0;
        public string LastSeenClipboard = "";
        public string Token = "ulas-pano";
        public string SharedDir = "";
        public string LogFile = "";
    }

    class MainForm : Form
    {
        private State st = new State();
        private NotifyIcon tray;
        private System.Windows.Forms.Timer pollTimer;

        public MainForm()
        {
            this.Text = "Pano Paylas (PC)";
            this.ShowInTaskbar = false;
            this.WindowState = FormWindowState.Minimized;
            this.Load += delegate(object s, EventArgs e) { this.Hide(); };

            string exeDir = AppDomain.CurrentDomain.BaseDirectory;
            st.SharedDir = @"C:\Pano";
            Directory.CreateDirectory(st.SharedDir);
            st.LogFile = Path.Combine(exeDir, "clip-sync.log");
            string tokenFile = Path.Combine(exeDir, "token.txt");
            if (File.Exists(tokenFile))
            {
                try
                {
                    string t = File.ReadAllText(tokenFile).Trim();
                    if (t.Length > 0) st.Token = t;
                }
                catch { }
            }
            try
            {
                string cur = Clipboard.GetText();
                if (!String.IsNullOrEmpty(cur)) { st.ServerText = cur; st.LastSeenClipboard = cur; }
            }
            catch { }

            tray = new NotifyIcon();
            tray.Icon = SystemIcons.Application;
            tray.Text = "Pano Paylas (PC) - calisiyor";
            tray.Visible = true;
            tray.DoubleClick += delegate(object s, EventArgs e) { ShowStatus(); };

            ContextMenu menu = new ContextMenu();
            menu.MenuItems.Add("Durum goster", delegate(object s, EventArgs e) { ShowStatus(); });
            menu.MenuItems.Add("Paylasim klasorunu ac", delegate(object s, EventArgs e)
            {
                try { System.Diagnostics.Process.Start("explorer.exe", "\"" + st.SharedDir + "\""); } catch { }
            });
            MenuItem autoItem = new MenuItem("Acilista baslat");
            autoItem.Checked = IsAutoStart();
            autoItem.Click += delegate(object s, EventArgs e)
            {
                autoItem.Checked = !autoItem.Checked;
                SetAutoStart(autoItem.Checked);
            };
            menu.MenuItems.Add(autoItem);
            menu.MenuItems.Add("-");
            menu.MenuItems.Add("Cikis", delegate(object s, EventArgs e) { Application.Exit(); });
            tray.ContextMenu = menu;

            pollTimer = new System.Windows.Forms.Timer();
            pollTimer.Interval = 700;
            pollTimer.Tick += PollTick;
            pollTimer.Start();

            Thread serverThread = new Thread(new ThreadStart(RunServer));
            serverThread.IsBackground = true;
            serverThread.Start();

            Log("basladi seq=" + st.Seq + " paylasim=" + st.SharedDir);
        }

        private bool IsAutoStart()
        {
            try
            {
                RegistryKey k = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Run", false);
                if (k == null) return false;
                object v = k.GetValue("ClipSyncPc");
                k.Close();
                return v != null;
            }
            catch { return false; }
        }

        private void SetAutoStart(bool on)
        {
            try
            {
                RegistryKey k = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Run", true);
                if (k == null) return;
                if (on) k.SetValue("ClipSyncPc", "\"" + Application.ExecutablePath + "\"");
                else k.DeleteValue("ClipSyncPc", false);
                k.Close();
            }
            catch { }
        }

        private void ShowStatus()
        {
            StringBuilder sb = new StringBuilder();
            sb.AppendLine("Calisiyor. Port: 8765");
            sb.AppendLine("Paylasim klasoru:");
            sb.AppendLine(st.SharedDir);
            sb.AppendLine("Pano sira(no): " + st.Seq);
            sb.AppendLine();
            sb.AppendLine("Yerel IP adresleri:");
            try
            {
                foreach (IPAddress ip in LocalIPv4s()) sb.AppendLine("http://" + ip + ":8765");
            }
            catch { }
            sb.AppendLine();
            sb.AppendLine("Cihazda bu IP, port 8765, anahtar ayni olmali (token.txt).");
            MessageBox.Show(this, sb.ToString(), "Pano Paylas (PC)", MessageBoxButtons.OK, MessageBoxIcon.Information);
        }

        private static List<IPAddress> LocalIPv4s()
        {
            List<IPAddress> list = new List<IPAddress>();
            try
            {
                IPHostEntry host = Dns.GetHostEntry(Dns.GetHostName());
                foreach (IPAddress ip in host.AddressList)
                {
                    if (ip.AddressFamily == AddressFamily.InterNetwork && !ip.Equals(IPAddress.Loopback)) list.Add(ip);
                }
            }
            catch { }
            return list;
        }

        private TransferForm transferForm;
        private int aktifTransfer = 0;
        private int sonYuzde = -1;

        private class TransferForm : Form
        {
            private Label etiketLbl;
            private ProgressBar bar;

            public TransferForm()
            {
                this.Text = "Pano Paylas - aktarim";
                this.StartPosition = FormStartPosition.Manual;
                Rectangle wa = Screen.PrimaryScreen.WorkingArea;
                this.Location = new Point(wa.Right - 372, wa.Bottom - 122);
                this.Size = new Size(360, 110);
                this.FormBorderStyle = FormBorderStyle.FixedToolWindow;
                this.TopMost = true;
                this.ShowInTaskbar = false;
                etiketLbl = new Label();
                etiketLbl.Dock = DockStyle.Top;
                etiketLbl.Height = 52;
                etiketLbl.Padding = new Padding(8, 8, 8, 0);
                etiketLbl.Text = "Aktarim...";
                this.Controls.Add(etiketLbl);
                bar = new ProgressBar();
                bar.Dock = DockStyle.Bottom;
                bar.Height = 24;
                bar.Minimum = 0;
                bar.Maximum = 100;
                bar.Value = 0;
                this.Controls.Add(bar);
            }

            public void Guncelle(string metin, int yuzde, bool belirsiz)
            {
                etiketLbl.Text = metin;
                if (belirsiz)
                {
                    bar.Style = ProgressBarStyle.Marquee;
                }
                else
                {
                    bar.Style = ProgressBarStyle.Continuous;
                    if (yuzde < 0) yuzde = 0;
                    if (yuzde > 100) yuzde = 100;
                    bar.Value = yuzde;
                }
            }
        }

        private void TransferBasla(string yon, string ad, long toplam)
        {
            Interlocked.Increment(ref aktifTransfer);
            sonYuzde = -1;
            TransferGuncelle(yon, ad, 0, toplam);
        }

        private void TransferIlerleme(string yon, string ad, long yapilan, long toplam)
        {
            TransferGuncelle(yon, ad, yapilan, toplam);
        }

        private void TransferBitir()
        {
            int kalan = Interlocked.Decrement(ref aktifTransfer);
            if (kalan <= 0)
            {
                aktifTransfer = 0;
                if (this.IsHandleCreated)
                {
                    try { this.BeginInvoke(new Action(delegate { TransferKapat(); })); } catch { }
                }
            }
        }

        private void TransferGuncelle(string yon, string ad, long yapilan, long toplam)
        {
            if (!this.IsHandleCreated) return;
            int yuzde = toplam > 0 ? (int)(yapilan * 100 / toplam) : 0;
            if (yuzde == sonYuzde && yapilan > 0) return;
            sonYuzde = yuzde;
            string etiket = yon + ": " + ad + Environment.NewLine
                + (yapilan / 1048576.0).ToString("0.0") + " / " + (toplam / 1048576.0).ToString("0.0") + " MB"
                + (toplam > 0 ? " (%" + yuzde + ")" : "");
            int yuzdeKopya = yuzde;
            bool belirsiz = toplam <= 0;
            try
            {
                this.BeginInvoke(new Action(delegate
                {
                    if (transferForm == null || transferForm.IsDisposed) transferForm = new TransferForm();
                    transferForm.Guncelle(etiket, yuzdeKopya, belirsiz);
                    if (!transferForm.Visible) transferForm.Show();
                }));
            }
            catch { }
        }

        private void TransferKapat()
        {
            try
            {
                if (transferForm != null && !transferForm.IsDisposed)
                {
                    transferForm.Hide();
                    transferForm.Close();
                    transferForm.Dispose();
                    transferForm = null;
                }
            }
            catch { }
        }

        private void PollTick(object sender, EventArgs e)
        {
            string cur = null;
            try { cur = Clipboard.GetText(); } catch { return; }
            if (String.IsNullOrEmpty(cur)) return;
            lock (st.Lock)
            {
                if (cur == st.LastSeenClipboard) return;
                st.LastSeenClipboard = cur;
                if (cur == st.ServerText) return; // cihazdan gelen metnin yankisi
                st.ServerText = cur;
                st.Seq++;
                Log("pc panosu degisti seq=" + st.Seq);
            }
        }

        public void Log(string msg)
        {
            try
            {
                string line = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss") + " " + msg + "\r\n";
                lock (st.Lock) { File.AppendAllText(st.LogFile, line, Encoding.UTF8); }
            }
            catch { }
        }

        // ---------- Sunucu ----------
        private void RunServer()
        {
            TcpListener listener = new TcpListener(IPAddress.Any, 8765);
            try { listener.Start(); }
            catch (Exception ex) { Log("sunucu baslayamadi: " + ex.Message); return; }
            Log("sunucu dinliyor :8765");
            while (true)
            {
                try
                {
                    TcpClient client = listener.AcceptTcpClient();
                    ThreadPool.QueueUserWorkItem(new WaitCallback(HandleClient), client);
                }
                catch { break; }
            }
        }

        private void HandleClient(object stateObj)
        {
            TcpClient client = stateObj as TcpClient;
            if (client == null) return;
            try
            {
                NetworkStream stream = client.GetStream();
                // Basliklari oku (\r\n\r\n sonuna kadar)
                MemoryStream headerMs = new MemoryStream();
                byte[] buf = new byte[4096];
                int headerEnd = -1;
                int totalRead = 0;
                while (headerEnd < 0)
                {
                    int n = stream.Read(buf, 0, buf.Length);
                    if (n <= 0) return;
                    headerMs.Write(buf, 0, n);
                    totalRead += n;
                    byte[] all = headerMs.ToArray();
                    for (int i = 0; i + 3 < all.Length; i++)
                    {
                        if (all[i] == 13 && all[i + 1] == 10 && all[i + 2] == 13 && all[i + 3] == 10) { headerEnd = i; break; }
                    }
                    if (totalRead > 65536) return;
                }
                byte[] headerBytes = headerMs.ToArray();
                string headerText = Encoding.ASCII.GetString(headerBytes, 0, headerEnd);
                string[] lines = headerText.Split(new string[] { "\r\n" }, StringSplitOptions.RemoveEmptyEntries);
                if (lines.Length == 0) return;
                string[] req = lines[0].Split(' ');
                if (req.Length < 2) return;
                string method = req[0].ToUpper();
                string rawPath = req[1];
                Dictionary<string, string> headers = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
                for (int i = 1; i < lines.Length; i++)
                {
                    int c = lines[i].IndexOf(':');
                    if (c > 0) headers[lines[i].Substring(0, c).Trim()] = lines[i].Substring(c + 1).Trim();
                }
                long contentLength = 0;
                string cl;
                if (headers.TryGetValue("Content-Length", out cl)) long.TryParse(cl, out contentLength);
                string pathEarly = Uri.UnescapeDataString(rawPath);
                int qe = pathEarly.IndexOf('?');
                if (qe >= 0) pathEarly = pathEarly.Substring(0, qe);
                if (method == "POST" && pathEarly.StartsWith("/files/"))
                {
                    string tokenE = "";
                    if (headers.ContainsKey("X-Clip-Token")) tokenE = headers["X-Clip-Token"];
                    if (tokenE != st.Token)
                    {
                        Send(stream, 401, "Unauthorized", "text/plain", Encoding.UTF8.GetBytes("anahtar hatali"));
                        return;
                    }
                    string nameE = Path.GetFileName(pathEarly.Substring(7));
                    if (nameE.Length > 0)
                    {
                        string fullE = Path.Combine(st.SharedDir, nameE);
                        string tmpE = Path.Combine(Path.GetTempPath(), "clipsync-" + Guid.NewGuid().ToString("N") + ".part");
                        long remaining = contentLength;
                        TransferBasla("Aliniyor (cihazdan)", nameE, contentLength);
                        using (FileStream fs = new FileStream(tmpE, FileMode.Create, FileAccess.Write, FileShare.None))
                        {
                            int alreadyE = headerBytes.Length - (headerEnd + 4);
                            if (alreadyE > 0 && remaining > 0)
                            {
                                int takeE = (int)Math.Min((long)alreadyE, remaining);
                                fs.Write(headerBytes, headerEnd + 4, takeE);
                                remaining -= takeE;
                            }
                            byte[] bufE = new byte[65536];
                            while (remaining > 0)
                            {
                                int wantE = (int)Math.Min(remaining, 65536L);
                                int nE = stream.Read(bufE, 0, wantE);
                                if (nE <= 0) break;
                                fs.Write(bufE, 0, nE);
                                remaining -= nE;
                                TransferIlerleme("Aliniyor (cihazdan)", nameE, contentLength - remaining, contentLength);
                            }
                            fs.Flush();
                        }
                        if (remaining > 0)
                        {
                            try { File.Delete(tmpE); } catch { }
                            TransferBitir();
                            Send(stream, 400, "Bad Request", "text/plain", Encoding.UTF8.GetBytes("yarim transfer"));
                            return;
                        }
                        if (File.Exists(fullE)) File.Delete(fullE);
                        File.Move(tmpE, fullE);
                        Log("dosya alindi: " + nameE + " len=" + new FileInfo(fullE).Length);
                        TransferBitir();
                        Send(stream, 200, "OK", "text/plain", Encoding.UTF8.GetBytes("ok"));
                        return;
                    }
                }
                // Govde: baslik sonrasi zaten okunan kisim + kalan
                MemoryStream bodyMs = new MemoryStream();
                int alreadyBody = headerBytes.Length - (headerEnd + 4);
                if (alreadyBody > 0 && contentLength > 0)
                {
                    int take = (int)Math.Min((long)alreadyBody, contentLength);
                    bodyMs.Write(headerBytes, headerEnd + 4, take);
                }
                while (bodyMs.Length < contentLength)
                {
                    int want = (int)Math.Min(contentLength - bodyMs.Length, 65536L);
                    byte[] bb = new byte[want];
                    int n = stream.Read(bb, 0, bb.Length);
                    if (n <= 0) break;
                    bodyMs.Write(bb, 0, n);
                }
                byte[] body = bodyMs.ToArray();

                string token = "";
                if (headers.ContainsKey("X-Clip-Token")) token = headers["X-Clip-Token"];
                if (token != st.Token)
                {
                    Send(stream, 401, "Unauthorized", "text/plain", Encoding.UTF8.GetBytes("anahtar hatali"));
                    return;
                }

                string path = Uri.UnescapeDataString(rawPath);
                int q = path.IndexOf('?');
                if (q >= 0) path = path.Substring(0, q);

                Log(method + " " + path + " len=" + body.Length);

                if (method == "GET" && path == "/ping")
                {
                    long s; lock (st.Lock) { s = st.Seq; }
                    Send(stream, 200, "OK", "text/plain", Encoding.UTF8.GetBytes("ok seq=" + s));
                }
                else if (method == "GET" && path == "/clipboard")
                {
                    string text; long s;
                    lock (st.Lock) { text = st.ServerText; s = st.Seq; }
                    string json = "{\"seq\":" + s + ",\"text\":\"" + JsonEscape(text) + "\"}";
                    Send(stream, 200, "OK", "application/json", Encoding.UTF8.GetBytes(json));
                }
                else if (method == "POST" && path == "/clipboard")
                {
                    string text = Encoding.UTF8.GetString(body);
                    long s;
                    lock (st.Lock)
                    {
                        st.ServerText = text;
                        st.LastSeenClipboard = text;
                        st.Seq++;
                        s = st.Seq;
                    }
                    if (this.IsHandleCreated)
                    {
                        this.BeginInvoke(new Action(delegate
                        {
                            try { Clipboard.SetText(text); } catch { }
                            try { tray.ShowBalloonTip(2000, "Pano Paylas", "Cihazdan metin alindi ve PC panosuna kopyalandi.", ToolTipIcon.Info); } catch { }
                        }));
                    }
                    Send(stream, 200, "OK", "text/plain", Encoding.UTF8.GetBytes("ok seq=" + s));
                }
                else if (method == "GET" && path == "/files")
                {
                    StringBuilder sb = new StringBuilder();
                    try
                    {
                        foreach (string f in Directory.GetFiles(st.SharedDir))
                        {
                            FileInfo fi = new FileInfo(f);
                            sb.AppendLine(fi.Name + "\t" + fi.Length);
                        }
                    }
                    catch { }
                    Send(stream, 200, "OK", "text/plain", Encoding.UTF8.GetBytes(sb.ToString()));
                }
                else if (method == "GET" && path.StartsWith("/files/"))
                {
                    string name = Path.GetFileName(path.Substring(7));
                    string full = Path.Combine(st.SharedDir, name);
                    if (name.Length == 0 || !File.Exists(full))
                    {
                        Send(stream, 404, "Not Found", "text/plain", Encoding.UTF8.GetBytes("yok"));
                    }
                    else
                    {
                        SendFile(stream, full);
                    }
                }
                else if (method == "POST" && path.StartsWith("/files/"))
                {
                    string name = Path.GetFileName(path.Substring(7));
                    if (name.Length == 0)
                    {
                        Send(stream, 400, "Bad Request", "text/plain", Encoding.UTF8.GetBytes("dosya adi yok"));
                    }
                    else
                    {
                        string full = Path.Combine(st.SharedDir, name);
                        File.WriteAllBytes(full, body);
                        Log("dosya alindi: " + name);
                        Send(stream, 200, "OK", "text/plain", Encoding.UTF8.GetBytes("ok"));
                    }
                }
                else
                {
                    Send(stream, 404, "Not Found", "text/plain", Encoding.UTF8.GetBytes("yok"));
                }
            }
            catch (Exception ex)
            {
                try { TransferBitir(); } catch { }
                Log("hata: " + ex.Message);
            }
            finally
            {
                try { client.Close(); } catch { }
            }
        }

        private static void Send(NetworkStream stream, int code, string reason, string contentType, byte[] body)
        {
            StringBuilder h = new StringBuilder();
            h.Append("HTTP/1.1 " + code + " " + reason + "\r\n");
            h.Append("Content-Type: " + contentType + "\r\n");
            h.Append("Content-Length: " + body.Length + "\r\n");
            h.Append("Connection: close\r\n");
            h.Append("\r\n");
            byte[] hb = Encoding.ASCII.GetBytes(h.ToString());
            stream.Write(hb, 0, hb.Length);
            if (body.Length > 0) stream.Write(body, 0, body.Length);
            stream.Flush();
        }

        private void SendFile(NetworkStream stream, string full)
        {
            long len = new FileInfo(full).Length;
            string ad = Path.GetFileName(full);
            StringBuilder h = new StringBuilder();
            h.Append("HTTP/1.1 200 OK\r\n");
            h.Append("Content-Type: application/octet-stream\r\n");
            h.Append("Content-Length: " + len + "\r\n");
            h.Append("Connection: close\r\n");
            h.Append("\r\n");
            byte[] hb = Encoding.ASCII.GetBytes(h.ToString());
            stream.Write(hb, 0, hb.Length);
            TransferBasla("Gonderiliyor (cihaza)", ad, len);
            try
            {
                long yapilan = 0;
                using (FileStream fs = new FileStream(full, FileMode.Open, FileAccess.Read, FileShare.Read))
                {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = fs.Read(buf, 0, buf.Length)) > 0)
                    {
                        stream.Write(buf, 0, n);
                        yapilan += n;
                        TransferIlerleme("Gonderiliyor (cihaza)", ad, yapilan, len);
                    }
                }
                stream.Flush();
            }
            finally
            {
                TransferBitir();
            }
        }

        private static string JsonEscape(string s)
        {
            if (s == null) return "";
            StringBuilder sb = new StringBuilder();
            foreach (char c in s)
            {
                switch (c)
                {
                    case '\\': sb.Append("\\\\"); break;
                    case '\"': sb.Append("\\\""); break;
                    case '\r': sb.Append("\\r"); break;
                    case '\n': sb.Append("\\n"); break;
                    case '\t': sb.Append("\\t"); break;
                    default:
                        if (c < 32) sb.Append("\\u" + ((int)c).ToString("x4"));
                        else sb.Append(c);
                        break;
                }
            }
            return sb.ToString();
        }
    }
}
