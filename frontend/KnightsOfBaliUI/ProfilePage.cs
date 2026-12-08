// ==================== ProfilePage.cs ====================
// "Me": identity from Java, this PC's auto-login state, and the two ways out
// (switch account, log out). Both clear the remembered user.
using System;
using System.Drawing;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class ProfilePage : UserControl, IAppPage
    {
        public event EventHandler LogoutRequested;

        private readonly Label subtitle;
        private readonly Label nameLabel;
        private readonly Label idLabel;
        private readonly Label roleLabel;
        private readonly Label statsLabel;

        public ProfilePage()
        {
            Dock = DockStyle.Fill;
            BackColor = Theme.Paper;

            Panel header = Ui.PageHeader("Me", "Your account on this PC", out subtitle);

            FlowLayoutPanel column = Ui.Column();

            Panel card = Ui.Card();
            card.Width = 360;

            FlowLayoutPanel identity = new FlowLayoutPanel();
            identity.FlowDirection = FlowDirection.TopDown;
            identity.WrapContents = false;
            identity.AutoSize = true;
            identity.Width = 330;

            nameLabel = new Label();
            nameLabel.Font = Theme.Display(19f, FontStyle.Bold);
            nameLabel.ForeColor = Theme.Sea;
            nameLabel.AutoSize = true;

            idLabel = new Label();
            idLabel.Font = Theme.Ui(9.5f, FontStyle.Regular);
            idLabel.ForeColor = Theme.Muted;
            idLabel.AutoSize = true;

            roleLabel = new Label();
            roleLabel.Font = Theme.Ui(9f, FontStyle.Bold);
            roleLabel.ForeColor = Theme.Brass;
            roleLabel.AutoSize = true;

            statsLabel = new Label();
            statsLabel.Font = Theme.Ui(10f, FontStyle.Regular);
            statsLabel.ForeColor = Theme.Ink;
            statsLabel.AutoSize = true;

            identity.Controls.Add(nameLabel);
            identity.Controls.Add(roleLabel);
            identity.Controls.Add(idLabel);
            identity.Controls.Add(statsLabel);
            card.Controls.Add(identity);

            Label noteHeading = Ui.Heading("Auto-login");
            Label note = Ui.Muted("This PC remembers your ID, so the next launch opens the map straight away. Logging out forgets it. Anyone with this computer can open your account while you stay signed in.");
            note.MaximumSize = new Size(340, 0);

            Button switchAccount = Ui.Quiet("Switch account");
            switchAccount.Click += delegate { RaiseLogout(); };

            Button logOut = Ui.Primary("Log out");
            logOut.Click += delegate { RaiseLogout(); };

            Label backend = Ui.Muted("Server: " + ApiClient.BaseUrl);

            column.Controls.Add(card);
            column.Controls.Add(noteHeading);
            column.Controls.Add(note);
            column.Controls.Add(switchAccount);
            column.Controls.Add(logOut);
            column.Controls.Add(backend);

            Controls.Add(column);
            Controls.Add(header);
        }

        public void OnPageShown()
        {
            if (!Session.IsLoggedIn)
            {
                nameLabel.Text = "Not signed in";
                roleLabel.Text = "";
                idLabel.Text = "";
                statsLabel.Text = "";
                return;
            }

            Session.Refresh();
            nameLabel.Text = Session.Name;
            roleLabel.Text = Session.Role;
            idLabel.Text = "ID " + Session.UserId;
            statsLabel.Text = Session.Points + " points   |   Level " + Session.Level
                            + "\n" + Session.Badge;
            subtitle.Text = "Signed in as " + Session.Name;
        }

        private void RaiseLogout()
        {
            if (LogoutRequested != null) { LogoutRequested(this, EventArgs.Empty); }
        }
    }
}
