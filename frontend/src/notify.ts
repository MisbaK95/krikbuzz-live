const KEY = 'krikbuzz.alerts';
export const canNotify = () => typeof window !== 'undefined' && 'Notification' in window;
export const alertsOn = () => {
  try { return canNotify() && Notification.permission === 'granted' && localStorage.getItem(KEY) === '1'; } catch { return false; }
};
export async function setAlerts(on: boolean) {
  if (on && canNotify() && Notification.permission !== 'granted') await Notification.requestPermission();
  try { localStorage.setItem(KEY, on ? '1' : '0'); } catch { /* preference is not saved */ }
  return alertsOn();
}
export async function notifyWicket(body: string) {
  if (!alertsOn()) return;
  const options = { body, tag: 'wicket', icon: '/icon-192.png' };
  try {
    const worker = await navigator.serviceWorker?.getRegistration();
    if (worker) await worker.showNotification('Wicket!', options);
    else new Notification('Wicket!', options);
  } catch { /* some browsers only allow one of the two */ }
}
