// ==================== RegisterPage.cs ====================
// SCREEN 1c: create an account (name + role). Java issues the ID and keeps
// the role rules; the app signs the new user in straight away.
using System;
using System.Drawing;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class RegisterPage : UserControl
    {
        public event EventHandler SignedIn;
        public event EventHandler BackRequested;

        private static readonly string[] RoleCodes = { "LOCAL", "TOURIST", "ORGANIZER", "GOV" };

        private readonly TextBox nameBox;
        private readonly ComboBox roleBox;
        private readonly TextBox passwordBox;
        private readonly Label errorLabel;
        private readonly Button createButton;

        public RegisterPage()
        {
            Dock = DockStyle.Fill;
            BackColor = Theme.Paper;

            Label ignoredSubtitle;
            Panel header = Ui.PageHeader("Create account", "Join a cleanup, earn eco points.", out ignoredSubtitle);

            FlowLayoutPanel column = Ui.Column();
            column.Padding = new Padding(24, 30, 24, 24);

            Label nameHeading = Ui.Heading("Your name");
            nameBox = Ui.Input("e.g. Kadek from Denpasar");
            nameBox.MaxLength = 40;

            Label roleHeading = Ui.Heading("I am a");
            roleBox = new ComboBox();
            roleBox.DropDownStyle = ComboBoxStyle.DropDownList;
            roleBox.Font = Theme.Ui(10.5f, FontStyle.Regular);
            roleBox.Width = 340;
            roleBox.Items.Add("Local Volunteer");
            roleBox.Items.Add("Tourist Volunteer");
            roleBox.Items.Add("Event Organizer");
            roleBox.Items.Add("Government Employee");
            roleBox.SelectedIndex = 0;
            roleBox.Margin = new Padding(0, 0, 0, 8);

            Label passwordHeading = Ui.Heading("Choose a password");
            passwordBox = Ui.Input("At least 6 characters");
            passwordBox.UseSystemPasswordChar = true;
            passwordBox.MaxLength = 64;

            Label hint = Ui.Muted("Local volunteers earn points for verified reports. Organizers host cleanups. Government employees verify cleanups and add bins.");
            hint.MaximumSize = new Size(340, 0);

            createButton = Ui.Primary("Create account");
            createButton.Click += Create_Click;

            errorLabel = Ui.Body("");
            errorLabel.ForeColor = Theme.Rust;
            errorLabel.Visible = false;
            errorLabel.MaximumSize = new Size(340, 0);

            LinkLabel back = new LinkLabel();
            back.Text = "I already have an account";
            back.Font = Theme.Ui(9.5f, FontStyle.Regular);
            back.LinkColor = Theme.Sea;
            back.AutoSize = true;
            back.Margin = new Padding(0, 10, 0, 0);
            back.LinkClicked += delegate
            {
                if (BackRequested != null) { BackRequested(this, EventArgs.Empty); }
            };

            column.Controls.Add(nameHeading);
            column.Controls.Add(nameBox);
            column.Controls.Add(roleHeading);
            column.Controls.Add(roleBox);
            column.Controls.Add(passwordHeading);
            column.Controls.Add(passwordBox);
            column.Controls.Add(hint);
            column.Controls.Add(createButton);
            column.Controls.Add(errorLabel);
            column.Controls.Add(back);

            Controls.Add(column);
            Controls.Add(header);
        }

        private void Create_Click(object sender, EventArgs e)
        {
            string name = nameBox.Text.Trim();
            if (name.Length == 0)
            {
                ShowError("Please type your name before registering.");
                nameBox.Focus();
                return;
            }
            string password = passwordBox.Text;
            if (password.Length < 6)
            {
                ShowError("Password must be at least 6 characters.");
                passwordBox.Focus();
                return;
            }

            createButton.Enabled = false;
            try
            {
                ApiClient api = new ApiClient();
                ApiResult result = new ApiResult(
                    api.Register(name, RoleCodes[roleBox.SelectedIndex], password));
                if (!result.IsOk)
                {
                    ShowError(result.ErrorMessage);
                    return;
                }

                // OK|<UserID>|Registered successfully - sign the new account in.
                string newUserId = result.Field(1);
                ApiResult login = Session.Login(newUserId, password);
                if (login != null)
                {
                    ShowError(login.ErrorMessage);
                    return;
                }
                MessageBox.Show("Registered. Your User ID is " + Session.UserId
                        + ".\nWrite the ID and password down - this PC will "
                        + "remember you next time.",
                    "Knights of Bali", MessageBoxButtons.OK, MessageBoxIcon.Information);

                if (SignedIn != null) { SignedIn(this, EventArgs.Empty); }
            }
            finally
            {
                createButton.Enabled = true;
            }
        }

        private void ShowError(string message)
        {
            errorLabel.Text = message;
            errorLabel.Visible = true;
        }
    }
}
