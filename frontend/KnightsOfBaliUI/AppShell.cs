// ==================== AppShell.cs ====================
// Member 4. The window that holds every screen: a header-free phone-shaped
// frame with one page at a time and a bottom navigation bar.
//
// Flow: launch -> remembered user? -> 1 s splash -> Map
//                  no user?        -> Welcome -> Sign in / Create account
// Logging out clears the remembered user and returns to Welcome.
using System;
using System.Drawing;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public interface IAppPage
    {
        void OnPageShown();
    }

    public class AppShell : Form
    {
        private readonly Panel host;
        private readonly NavBar nav;

        private readonly MapPage mapPage;
        private EventsPage eventsPage;
        private EcoPage ecoPage;
        private AiPage aiPage;
        private ProfilePage profilePage;

        public AppShell()
        {
            Text = "Knights of Bali";
            StartPosition = FormStartPosition.CenterScreen;
            ClientSize = new Size(430, 860);
            MinimumSize = new Size(380, 640);
            BackColor = Theme.Paper;
            Font = Theme.Ui(9.5f, FontStyle.Regular);
            DoubleBuffered = true;

            host = new Panel();
            host.Dock = DockStyle.Fill;
            host.BackColor = Theme.Paper;

            nav = new NavBar();
            nav.ItemChosen += Nav_ItemChosen;
            nav.Visible = false;

            Controls.Add(host);
            Controls.Add(nav);

            // A rejected token anywhere in the app (expired after 24 h,
            // revoked, or the backend restarted) logs the user out here.
            Session.SessionExpired += delegate
            {
                SessionStore.Clear();
                Text = "Knights of Bali";
                ShowWelcome("Your session expired - please sign in again.");
            };

            mapPage = new MapPage();
            Theme.Apply(this);
            ShowWelcome("");
        }

        protected override void OnShown(EventArgs e)
        {
            base.OnShown(e);
            ClampToScreen();

            // The remembered secret is the login token. A probe call checks
            // it is still alive; a remembered (memory-only) password also
            // re-reads the exact profile through /api/login.
            SessionStore.Remembered remembered = SessionStore.Load();
            if (remembered == null)
            {
                ShowWelcome("");
                return;
            }

            ShowSplash("Welcome back");
            Timer timer = new Timer();
            timer.Interval = 900;
            timer.Tick += delegate
            {
                timer.Stop();
                timer.Dispose();
                ApiResult result = Session.LoginByToken(remembered.Token,
                    rememberedPassword, remembered.UserId, remembered.Role,
                    remembered.Name, remembered.Points, remembered.Level,
                    remembered.Badge);
                if (result != null)
                {
                    // Token dead (restart / 24 h passed / revoked): sign-in
                    // screen, never a silent entry.
                    SessionStore.Clear();
                    ShowWelcome("Your session expired - please sign in again.");
                    return;
                }
                OpenMain();
            };
            timer.Start();
        }

        private void ClampToScreen()
        {
            Rectangle area = Screen.FromControl(this).WorkingArea;
            if (Width > area.Width - 16) { Width = area.Width - 16; }
            if (Height > area.Height - 16) { Height = area.Height - 16; }
        }

        // ---------------- screens ----------------

        private void ShowSplash(string message)
        {
            nav.Visible = false;
            host.Controls.Clear();
            host.Controls.Add(new SplashPage(message));
        }

        public void ShowWelcome(string message)
        {
            nav.Visible = false;
            WelcomePage welcome = new WelcomePage(message);
            welcome.SignInRequested += delegate { ShowSignIn(); };
            welcome.CreateAccountRequested += delegate { ShowRegister(); };
            host.Controls.Clear();
            host.Controls.Add(welcome);
        }

        private void ShowSignIn()
        {
            SignInPage page = new SignInPage();
            page.SignedIn += delegate { RememberSession(); OpenMain(); };
            page.BackRequested += delegate { ShowWelcome(""); };
            host.Controls.Clear();
            host.Controls.Add(page);
        }

        private void ShowRegister()
        {
            RegisterPage page = new RegisterPage();
            page.SignedIn += delegate { RememberSession(); OpenMain(); };
            page.BackRequested += delegate { ShowWelcome(""); };
            host.Controls.Clear();
            host.Controls.Add(page);
        }

        // "Remember me on this PC": keep the token (the 24-hour key the
        // backend issued) and the profile fields in session.txt; the
        // password the user just typed stays in memory for this run only -
        // it is never written to disk - so the relaunch probe can re-read
        // the exact profile through /api/login.
        private string rememberedPassword = "";

        private void RememberSession()
        {
            rememberedPassword = Session.Password;
            SessionStore.Save(Session.Token, Session.UserId, Session.Role,
                Session.Name, Session.Points, Session.Level, Session.Badge);
        }

        private void OpenMain()
        {
            nav.Visible = true;
            nav.SetActive(0);
            Text = "Knights of Bali - " + Session.Name;
            ShowPage(mapPage);
            mapPage.ReloadAll();
        }

        public void ShowPage(UserControl page)
        {
            host.Controls.Clear();
            host.Controls.Add(page);
            // Pages created after startup (Events, Eco, AI, Me) missed the
            // Apply() pass, which left their grids and buttons unstyled.
            Theme.Apply(page);
            IAppPage refreshable = page as IAppPage;
            if (refreshable != null) { refreshable.OnPageShown(); }
        }

        private void Nav_ItemChosen(object sender, int index)
        {
            if (index == 0) { ShowPage(mapPage); mapPage.ReloadAll(); return; }
            if (index == 1)
            {
                if (eventsPage == null)
                {
                    eventsPage = new EventsPage();
                    eventsPage.ShowOnMapRequested += delegate(GeoPoint point)
                    {
                        nav.SetActive(0);
                        ShowPage(mapPage);
                        mapPage.FocusOn(point);
                    };
                }
                ShowPage(eventsPage);
                return;
            }
            if (index == 2)
            {
                if (ecoPage == null) { ecoPage = new EcoPage(); }
                ShowPage(ecoPage);
                return;
            }
            if (index == 3)
            {
                if (aiPage == null) { aiPage = new AiPage(); }
                ShowPage(aiPage);
                return;
            }
            if (profilePage == null)
            {
                profilePage = new ProfilePage();
                profilePage.LogoutRequested += delegate
                {
                    // Revoke the session server-side first; a failure (backend
                    // down) still logs the user out of this window.
                    try { new ApiClient().Logout(Session.Token); }
                    catch (Exception) { }
                    rememberedPassword = "";
                    SessionStore.Clear();
                    Session.Logout();
                    Text = "Knights of Bali";
                    ShowWelcome("");
                };
            }
            ShowPage(profilePage);
        }

        // ---------------- splash ----------------

        private class SplashPage : UserControl
        {
            public SplashPage(string message)
            {
                Dock = DockStyle.Fill;
                BackColor = Theme.Sea;

                Label wordmark = new Label();
                wordmark.Text = "Knights of Bali";
                wordmark.Font = Theme.Display(30f, FontStyle.Bold);
                wordmark.ForeColor = Theme.Surface;
                wordmark.AutoSize = true;

                Label sub = new Label();
                sub.Text = message + " - keeping Bali clean";
                sub.Font = Theme.Ui(10.5f, FontStyle.Regular);
                sub.ForeColor = Theme.SeaMist;
                sub.AutoSize = true;

                FlowLayoutPanel stack = new FlowLayoutPanel();
                stack.FlowDirection = FlowDirection.TopDown;
                stack.WrapContents = false;
                stack.AutoSize = true;
                stack.Location = new Point(30, 300);
                stack.Controls.Add(wordmark);
                stack.Controls.Add(sub);
                Controls.Add(stack);

                Theme.AddPolengBand(this, 12);
            }
        }
    }
}
