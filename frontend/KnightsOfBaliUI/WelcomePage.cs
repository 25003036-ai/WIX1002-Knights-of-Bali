// ==================== WelcomePage.cs ====================
// SCREEN 1: a photograph of the strait at dusk, darkened so white type sits on
// it comfortably. One promise, one primary action, one quiet alternative.
// This is the only screen with a photograph; the rest of the app is type,
// space and one coloured accent per card.
using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.IO;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class WelcomePage : UserControl
    {
        public event EventHandler SignInRequested;
        public event EventHandler CreateAccountRequested;

        private static Image heroPhoto;

        public WelcomePage(string message)
        {
            Dock = DockStyle.Fill;
            BackColor = Theme.Paper;

            Panel hero = new Panel();
            hero.Dock = DockStyle.Top;
            hero.Height = 440;
            hero.BackColor = Theme.Sea;

            // The photo is painted by the panel itself (draw image, then a
            // dark scrim) so the labels can be transparent and the image never
            // flashes over them while the form is resized.
            hero.Paint += delegate(object sender, PaintEventArgs e)
            {
                DrawHero(e.Graphics, hero.ClientSize);
            };
            hero.Resize += delegate { hero.Invalidate(); };

            Label wordmark = new Label();
            wordmark.Text = "Knights of Bali";
            wordmark.Font = Theme.Display(29f, FontStyle.Bold);
            wordmark.ForeColor = Theme.Surface;
            wordmark.BackColor = Color.Transparent;
            wordmark.AutoSize = true;
            wordmark.Location = new Point(32, 226);

            Label promise = new Label();
            promise.Text = "The island's clean-up map,\nkept by the people on it.";
            promise.Font = Theme.Ui(14f, FontStyle.Regular);
            promise.ForeColor = Theme.Surface;
            promise.BackColor = Color.Transparent;
            // Fixed box: AutoSize + two lines is what let the promise run
            // into the sentence below it.
            promise.AutoSize = false;
            promise.Size = new Size(356, 60);
            promise.Location = new Point(34, 288);

            Label how = new Label();
            how.Text = "Photograph a dirty spot. Other volunteers see it on the map. "
                     + "A government verifier closes it with proof.";
            how.Font = Theme.Ui(9.5f, FontStyle.Regular);
            how.ForeColor = Color.FromArgb(205, 226, 221);
            how.BackColor = Color.Transparent;
            how.AutoSize = false;
            how.Size = new Size(330, 58);
            how.Location = new Point(36, 360);

            hero.Controls.Add(wordmark);
            hero.Controls.Add(promise);
            hero.Controls.Add(how);

            FlowLayoutPanel actions = new FlowLayoutPanel();
            actions.Dock = DockStyle.Fill;
            actions.FlowDirection = FlowDirection.TopDown;
            actions.WrapContents = false;
            actions.Padding = new Padding(34, 34, 34, 18);
            actions.BackColor = Theme.Paper;

            Button signIn = Ui.Primary("Sign in");
            signIn.Click += delegate
            {
                if (SignInRequested != null) { SignInRequested(this, EventArgs.Empty); }
            };

            LinkLabel create = Ui.Link("Create an account instead");
            create.Margin = new Padding(0, 12, 0, 0);
            create.LinkClicked += delegate
            {
                if (CreateAccountRequested != null) { CreateAccountRequested(this, EventArgs.Empty); }
            };

            Label note = Ui.Muted("We remember you on this PC after the first sign-in.");
            note.MaximumSize = new Size(330, 0);
            note.Margin = new Padding(0, 22, 0, 0);

            actions.Controls.Add(signIn);
            actions.Controls.Add(create);
            actions.Controls.Add(note);

            if (!string.IsNullOrEmpty(message))
            {
                Label problem = Ui.Body(message);
                problem.ForeColor = Theme.Rust;
                problem.MaximumSize = new Size(330, 0);
                actions.Controls.Add(problem);
            }

            Label backend = Ui.Muted("Backend: " + ApiClient.BaseUrl);
            backend.ForeColor = Theme.Muted;
            backend.Margin = new Padding(0, 14, 0, 0);
            actions.Controls.Add(backend);

            Controls.Add(actions);
            Controls.Add(hero);
        }

        // Draws the photograph as a cover crop (no stretching) and lays a dark
        // teal scrim over it so white type keeps its contrast on any crop.
        private static void DrawHero(Graphics graphics, Size size)
        {
            graphics.InterpolationMode = InterpolationMode.HighQualityBicubic;
            Image photo = HeroPhoto();
            if (photo != null && size.Width > 0 && size.Height > 0)
            {
                float scale = Math.Max((float)size.Width / photo.Width,
                                       (float)size.Height / photo.Height);
                int width = (int)(photo.Width * scale);
                int height = (int)(photo.Height * scale);
                graphics.DrawImage(photo,
                    new Rectangle((size.Width - width) / 2, (size.Height - height) / 2,
                        width, height));
            }
            // Two scrims: a flat wash for base contrast, then a vertical fade
            // that is nearly solid where the type sits. White text over a
            // photograph needs the dark area to be dark, not a film.
            using (SolidBrush scrim = new SolidBrush(Color.FromArgb(138, 8, 32, 30)))
            {
                graphics.FillRectangle(scrim, 0, 0, size.Width, size.Height);
            }
            Rectangle bottom = new Rectangle(0, size.Height / 3,
                size.Width, size.Height - (size.Height / 3));
            using (LinearGradientBrush fade = new LinearGradientBrush(bottom,
                Color.FromArgb(10, 8, 32, 30), Color.FromArgb(205, 8, 32, 30),
                LinearGradientMode.Vertical))
            {
                graphics.FillRectangle(fade, bottom);
            }
        }

        private static Image HeroPhoto()
        {
            if (heroPhoto != null) { return heroPhoto; }
            try
            {
                string path = Path.Combine(AppContext.BaseDirectory, "assets", "hero.jpg");
                if (File.Exists(path))
                {
                    using (Image loaded = Image.FromFile(path))
                    {
                        heroPhoto = new Bitmap(loaded);
                    }
                }
            }
            catch (Exception)
            {
                heroPhoto = null;
            }
            return heroPhoto;
        }
    }
}
