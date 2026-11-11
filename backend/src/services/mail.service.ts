export interface MailProvider {
  sendMail(to: string, subject: string, html: string): Promise<void>;
}

class ConsoleMailProvider implements MailProvider {
  async sendMail(to: string, subject: string, html: string): Promise<void> {
    console.log(`[MAIL] To: ${to} | Subject: ${subject}`);
  }
}

let provider: MailProvider = new ConsoleMailProvider();

export function getMailProvider(): MailProvider {
  return provider;
}

export function setMailProvider(p: MailProvider): void {
  provider = p;
}

export async function initMailProvider(): Promise<void> {
  const { config } = await import('../config/index.js');
  if (config.smtp.host && config.smtp.user) {
    try {
      const nodemailer = await import('nodemailer');
      const transporter = nodemailer.default.createTransport({
        host: config.smtp.host,
        port: config.smtp.port,
        secure: config.smtp.port === 465,
        auth: {
          user: config.smtp.user,
          pass: config.smtp.pass,
        },
      });

      provider = {
        async sendMail(to: string, subject: string, html: string): Promise<void> {
          await transporter.sendMail({
            from: config.smtp.from,
            to,
            subject,
            html,
          });
        },
      };
      console.log('[MAIL] SMTP provider configured');
    } catch (err) {
      console.warn('[MAIL] Failed to init SMTP, falling back to console:', err);
    }
  } else {
    console.log('[MAIL] No SMTP configured, using console provider');
  }
}
