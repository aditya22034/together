import { expect, test, type BrowserContext, type Page } from '@playwright/test'
import { randomUUID } from 'node:crypto'

async function register(page: Page, name: string, email: string, next?: string) {
  await page.goto('/register' + (next ? '?next=' + encodeURIComponent(next) : ''))
  await page.getByLabel('Display name').fill(name)
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill('only-a-browser-test-password')
  await page.getByLabel('Date of birth').fill('1990-01-01')
  await page.getByRole('button', { name: 'Create account' }).click()
}

async function mockYouTube(context: BrowserContext) {
  await context.route('https://www.youtube.com/iframe_api', (route) => route.fulfill({
    contentType: 'application/javascript',
    body: `
      window.YT = { Player: class {
        constructor(container, settings) {
          this.container = container;
          this.container.dataset.testid = 'mock-youtube';
          this.time = 0;
          this.state = 5;
          setTimeout(() => settings.events.onReady({ target: this }), 0);
        }
        cueVideoById(id, time) { this.container.dataset.video = id; this.seekTo(time); this.pauseVideo(); }
        loadVideoById(id, time) { this.cueVideoById(id, time); this.playVideo(); }
        seekTo(time) { this.time = time; this.container.dataset.position = time; }
        playVideo() { this.state = 1; this.container.dataset.playing = 'true'; }
        pauseVideo() { this.state = 2; this.container.dataset.playing = 'false'; }
        getCurrentTime() { return this.time; }
        getPlayerState() { return this.state; }
        destroy() { this.container.remove(); }
      } };
      window.onYouTubeIframeAPIReady();
    `,
  }))
}

test('private invite, live message, media signalling, history and room closure', async ({ browser, baseURL }) => {
  const host = await browser.newContext({ baseURL, permissions: ['clipboard-read', 'clipboard-write', 'camera', 'microphone'] })
  const guest = await browser.newContext({ baseURL, permissions: ['camera', 'microphone'] })
  await Promise.all([mockYouTube(host), mockYouTube(guest)])
  const hostPage = await host.newPage()
  const guestPage = await guest.newPage()
  const id = randomUUID()
  try {
    await register(hostPage, 'Arun', 'arun-' + id + '@example.test')
    await expect(hostPage).toHaveURL(/\/rooms$/)
    await hostPage.getByLabel('Room name').fill('Weekend living room')
    await hostPage.getByRole('button', { name: 'Create room' }).click()
    await expect(hostPage.getByRole('heading', { name: 'Weekend living room' })).toBeVisible()
    await hostPage.getByRole('button', { name: 'Copy invite' }).click()
    const invite = await hostPage.evaluate(() => navigator.clipboard.readText())
    const next = new URL(invite).pathname
    await register(guestPage, 'Meera', 'meera-' + id + '@example.test', next)
    await guestPage.getByRole('button', { name: 'Join room' }).click()
    await expect(guestPage.getByRole('heading', { name: 'Weekend living room' })).toBeVisible()
    await expect(hostPage.getByText('Meera', { exact: true })).toBeVisible()
    await guestPage.getByRole('textbox', { name: 'Message' }).fill('Hello from the guest')
    await guestPage.getByRole('button', { name: 'Send message' }).click()
    await expect(hostPage.getByText('Hello from the guest')).toBeVisible()
    await hostPage.reload()
    await expect(hostPage.getByText('Hello from the guest')).toBeVisible()

    await hostPage.getByLabel('YouTube link').fill('https://youtu.be/M7lc1UVf-VE')
    await hostPage.getByRole('button', { name: 'Load video' }).click()
    await expect(guestPage.getByTestId('mock-youtube')).toHaveAttribute('data-video', 'M7lc1UVf-VE')
    await hostPage.getByLabel('Playback time in seconds').fill('42')
    await hostPage.getByRole('button', { name: 'Seek' }).click()
    await expect(guestPage.getByTestId('mock-youtube')).toHaveAttribute('data-position', '42')
    await hostPage.getByRole('button', { name: 'Play for everyone' }).click()
    await expect(guestPage.getByTestId('mock-youtube')).toHaveAttribute('data-playing', 'true')
    await guestPage.reload()
    await expect(guestPage.getByTestId('mock-youtube')).toHaveAttribute('data-playing', 'true')

    await hostPage.getByRole('button', { name: 'Join video' }).click()
    await guestPage.getByRole('button', { name: 'Join video' }).click()
    await expect(hostPage.getByLabel('Guest media')).toBeVisible({ timeout: 20_000 })
    await expect(guestPage.getByLabel('Guest media')).toBeVisible({ timeout: 20_000 })
    await expect.poll(() => guestPage.getByLabel('Guest media').evaluate(
      (video: HTMLVideoElement) => video.videoWidth,
    ), { timeout: 12000 }).toBeGreaterThan(0)
    await hostPage.getByRole('button', { name: 'Mute', exact: true }).click()
    await expect(hostPage.getByRole('button', { name: 'Unmute' })).toBeVisible()
    await guestPage.getByRole('button', { name: 'Leave call' }).click()
    await expect(hostPage.getByText('Waiting for another caller')).toBeVisible()

    await hostPage.getByRole('button', { name: 'Close room', exact: true }).click()
    await hostPage.getByRole('button', { name: 'Yes, close room' }).click()
    await expect(hostPage).toHaveURL(/\/rooms$/)
    await expect(guestPage.getByRole('alert')).toContainText('Room unavailable')
  } finally {
    await host.close()
    await guest.close()
  }
})
