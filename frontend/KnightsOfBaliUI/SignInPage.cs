// ==================== SignInPage.cs ====================
// SCREEN 1b: sign in with the User ID Java issued at registration, plus
// its password. The backend is the only judge of both.
using System;
using System.Drawing;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class SignInPage : UserControl
    {
        public event EventHandler SignedIn;
        public event EventHandler BackRequested;

        private readonly TextBox userIdBox;
        private readonly TextBox passwordBox;
        private readonly Label errorLabel;

        public SignInPage()
        {
            Dock = DockStyle.Fill;
            BackColor = Theme.Paper;

            Label ignoredSubtitle;
            Panel header = Ui.PageHeader("Sign in", "Use the ID you got at registration.", out ignoredSubtitle);

            FlowLayoutPanel column = Ui.Column();
            column.Padding = new Padding(24, 34, 24, 24);

            Label heading = Ui.Heading("Your user ID");
            userIdBox = Ui.Input("e.g. U001");
            userIdBox.CharacterCasing = CharacterCasing.Upper;
            userIdBox.MaxLength = 8;

            Label passwordHeading = Ui.Heading("Your password");
            passwordBox = Ui.Input("At least 6 characters");
            passwordBox.UseSystemPasswordChar = true;

            Label hint = Ui.Muted("Signing in to a seeded demo account the first time sets that password for it.");
            hint.MaximumSize = new Size(340, 0);

            Button submit = Ui.Primary("Sign in");
            submit.Click += Submit_Click;

            errorLabel = Ui.Body("");
            errorLabel.ForeColor = Theme.Rust;
            errorLabel.Visible = false;
            errorLabel.MaximumSize = new Size(340, 0);

            LinkLabel back = new LinkLabel();
            back.Text = "Back to welcome";
            back.Font = Theme.Ui(9.5f, FontStyle.Regular);
            back.LinkColor = Theme.Sea;
            back.AutoSize = true;
            back.Margin = new Padding(0, 8, 0, 0);
            back.LinkClicked += delegate
            {
                if (BackRequested != null) { BackRequested(this, EventArgs.Empty); }
            };

            column.Controls.Add(heading);
            column.Controls.Add(userIdBox);
            column.Controls.Add(passwordHeading);
            column.Controls.Add(passwordBox);
            column.Controls.Add(hint);
            column.Controls.Add(submit);
            column.Controls.Add(errorLabel);
            column.Controls.Add(back);

            Controls.Add(column);
            Controls.Add(header);

            // Enter submits, like a phone keyboard's Go key.
            userIdBox.KeyDown += delegate(object sender, KeyEventArgs e)
            {
                if (e.KeyCode == Keys.Enter)
                {
                    e.SuppressKeyPress = true;
                    Submit_Click(sender, EventArgs.Empty);
                }
            };
            passwordBox.KeyDown += delegate(object sender, KeyEventArgs e)
            {
                if (e.KeyCode == Keys.Enter)
                {
                    e.SuppressKeyPress = true;
                    Submit_Click(sender, EventArgs.Empty);
                }
            };
        }

        private void Submit_Click(object sender, EventArgs e)
        {
            string userId = userIdBox.Text.Trim().ToUpperInvariant();
            if (userId.Length == 0)
            {
                ShowError("Please type your User ID, e.g. U001.");
                userIdBox.Focus();
                return;
            }
            string password = passwordBox.Text;
            if (password.Length == 0)
            {
                ShowError("Please type your password.");
                passwordBox.Focus();
                return;
            }

            ApiResult result = Session.Login(userId, password);
            if (result != null)
            {
                ShowError(result.ErrorMessage);
                return;
            }
            if (SignedIn != null) { SignedIn(this, EventArgs.Empty); }
        }

        private void ShowError(string message)
        {
            errorLabel.Text = message;
            errorLabel.Visible = true;
        }
    }
}
