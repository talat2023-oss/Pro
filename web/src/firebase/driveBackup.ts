import { GoogleAuthProvider, reauthenticateWithPopup, signInWithPopup } from 'firebase/auth';
import { getFirebaseServices } from './config';

export const DRIVE_FILE_SCOPE = 'https://www.googleapis.com/auth/drive.file';
const BACKUP_FOLDER_NAME = 'Attendance Pro Backups';
const SS_DRIVE_TOKEN = 'attpro_drive_token_v1';
const SS_DRIVE_EXPIRY = 'attpro_drive_token_exp_v1';
const LS_DRIVE_AUTO_ENABLED = 'attpro_drive_auto_daily_v1';
const LS_DRIVE_LAST_BACKUP = 'attpro_drive_last_backup_v1';

export interface DriveBackupFile {
  id: string;
  name: string;
  modifiedTime: string;
  sizeBytes: number;
}

export function getCachedDriveAccessToken(): string {
  try {
    const token = sessionStorage.getItem(SS_DRIVE_TOKEN) || '';
    const exp = Number(sessionStorage.getItem(SS_DRIVE_EXPIRY) || '0');
    if (token && exp > Date.now() + 60_000) return token;
  } catch {
    // ignore storage restriction
  }
  return '';
}

export function clearDriveTokenCache(): void {
  try {
    sessionStorage.removeItem(SS_DRIVE_TOKEN);
    sessionStorage.removeItem(SS_DRIVE_EXPIRY);
  } catch {
    // ignore
  }
}

function saveDriveTokenCache(token: string): void {
  try {
    sessionStorage.setItem(SS_DRIVE_TOKEN, token);
    sessionStorage.setItem(SS_DRIVE_EXPIRY, String(Date.now() + 50 * 60 * 1000));
  } catch {
    // ignore
  }
}

export function isWebDriveAutoBackupEnabled(): boolean {
  try {
    return localStorage.getItem(LS_DRIVE_AUTO_ENABLED) !== 'false';
  } catch {
    return true;
  }
}

export function setWebDriveAutoBackupEnabled(enabled: boolean): void {
  try {
    localStorage.setItem(LS_DRIVE_AUTO_ENABLED, String(enabled));
  } catch {
    // ignore
  }
}

export function getLastWebDriveBackupTime(): number {
  try {
    return Number(localStorage.getItem(LS_DRIVE_LAST_BACKUP) || '0') || 0;
  } catch {
    return 0;
  }
}

export function setLastWebDriveBackupTime(ts: number): void {
  try {
    localStorage.setItem(LS_DRIVE_LAST_BACKUP, String(ts));
  } catch {
    // ignore
  }
}

export async function requestGoogleDriveAccessToken(forcePrompt = false): Promise<string> {
  if (!forcePrompt) {
    const cached = getCachedDriveAccessToken();
    if (cached) return cached;
  }

  const svc = getFirebaseServices();
  if (!svc) throw new Error('Firebase Web config missing');

  const provider = new GoogleAuthProvider();
  provider.addScope(DRIVE_FILE_SCOPE);
  const hintEmail = svc.auth.currentUser?.email || '';
  provider.setCustomParameters({
    prompt: forcePrompt ? 'consent' : 'select_account',
    include_granted_scopes: 'true',
    ...(hintEmail ? { login_hint: hintEmail } : {})
  });

  const result = svc.auth.currentUser
    ? await reauthenticateWithPopup(svc.auth.currentUser, provider)
    : await signInWithPopup(svc.auth, provider);

  const cred = GoogleAuthProvider.credentialFromResult(result);
  if (!cred?.accessToken) {
    throw new Error('لم يتم استلام تصريح الوصول إلى Google Drive');
  }
  saveDriveTokenCache(cred.accessToken);
  return cred.accessToken;
}

class DriveHttpError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

async function driveJsonFetch(url: string, accessToken: string, init: RequestInit = {}) {
  const res = await fetch(url, {
    ...init,
    headers: {
      Authorization: `Bearer ${accessToken}`,
      ...(init.headers || {})
    }
  });
  if (!res.ok) {
    if (res.status === 401) clearDriveTokenCache();
    const errText = await res.text().catch(() => '');
    throw new DriveHttpError(res.status, `Drive API (${res.status}): ${errText || res.statusText}`);
  }
  return res;
}

export async function findOrCreateBackupFolder(accessToken: string): Promise<string> {
  const q = encodeURIComponent(
    `name='${BACKUP_FOLDER_NAME}' and mimeType='application/vnd.google-apps.folder' and trashed=false`
  );
  const searchRes = await driveJsonFetch(
    `https://www.googleapis.com/drive/v3/files?q=${q}&fields=files(id,name)&spaces=drive`,
    accessToken
  );
  const searchJson = (await searchRes.json()) as { files?: Array<{ id: string; name: string }> };
  if (searchJson.files && searchJson.files.length > 0) {
    return searchJson.files[0].id;
  }

  const createRes = await driveJsonFetch('https://www.googleapis.com/drive/v3/files?fields=id', accessToken, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      name: BACKUP_FOLDER_NAME,
      mimeType: 'application/vnd.google-apps.folder'
    })
  });
  const created = (await createRes.json()) as { id: string };
  return created.id;
}

async function uploadWithToken(
  accessToken: string,
  payload: unknown,
  fileName?: string
): Promise<DriveBackupFile> {
  const folderId = await findOrCreateBackupFolder(accessToken);

  const stamp = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
  const safeName = (fileName || `AttendancePro_Web_Backup_${stamp}.json`).trim();
  const jsonBody = JSON.stringify(payload, null, 2);

  const boundary = `attpro_drive_${Date.now()}`;
  const metadataPart = JSON.stringify({
    name: safeName,
    mimeType: 'application/json',
    parents: [folderId]
  });

  const multipartBody = [
    `--${boundary}`,
    'Content-Type: application/json; charset=UTF-8',
    '',
    metadataPart,
    `--${boundary}`,
    'Content-Type: application/json; charset=UTF-8',
    '',
    jsonBody,
    `--${boundary}--`
  ].join('\r\n');

  const uploadRes = await driveJsonFetch(
    'https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime,size',
    accessToken,
    {
      method: 'POST',
      headers: {
        'Content-Type': `multipart/related; boundary=${boundary}`
      },
      body: multipartBody
    }
  );
  const uploaded = (await uploadRes.json()) as {
    id: string;
    name: string;
    modifiedTime?: string;
    size?: string;
  };
  setLastWebDriveBackupTime(Date.now());
  return {
    id: uploaded.id,
    name: uploaded.name || safeName,
    modifiedTime: uploaded.modifiedTime || new Date().toISOString(),
    sizeBytes: Number(uploaded.size || jsonBody.length)
  };
}

export async function uploadJsonBackupToDrive(
  payload: unknown,
  fileName?: string,
  silentOnly = false
): Promise<DriveBackupFile> {
  const initialToken = silentOnly
    ? getCachedDriveAccessToken()
    : await requestGoogleDriveAccessToken(false);
  if (!initialToken) {
    throw new Error('لم يتم ربط جلسة Google Drive بعد');
  }
  try {
    return await uploadWithToken(initialToken, payload, fileName);
  } catch (err) {
    if (err instanceof DriveHttpError && err.status === 401 && !silentOnly) {
      const freshToken = await requestGoogleDriveAccessToken(true);
      return await uploadWithToken(freshToken, payload, fileName);
    }
    throw err;
  }
}

export async function listDriveBackups(): Promise<{ accessToken: string; files: DriveBackupFile[] }> {
  let accessToken = await requestGoogleDriveAccessToken(false);
  try {
    return await listDriveBackupsWithToken(accessToken);
  } catch (err) {
    if (err instanceof DriveHttpError && err.status === 401) {
      accessToken = await requestGoogleDriveAccessToken(true);
      return await listDriveBackupsWithToken(accessToken);
    }
    throw err;
  }
}

async function listDriveBackupsWithToken(
  accessToken: string
): Promise<{ accessToken: string; files: DriveBackupFile[] }> {
  const folderId = await findOrCreateBackupFolder(accessToken);
  const q = encodeURIComponent(`'${folderId}' in parents and trashed=false`);
  const res = await driveJsonFetch(
    `https://www.googleapis.com/drive/v3/files?q=${q}&orderBy=modifiedTime desc&pageSize=20&fields=files(id,name,modifiedTime,size)`,
    accessToken
  );
  const json = (await res.json()) as {
    files?: Array<{ id: string; name: string; modifiedTime?: string; size?: string }>;
  };
  const files = (json.files || []).map((f) => ({
    id: f.id,
    name: f.name,
    modifiedTime: f.modifiedTime || '',
    sizeBytes: Number(f.size || 0)
  }));
  return { accessToken, files };
}

export async function downloadDriveBackup(accessToken: string, fileId: string): Promise<string> {
  const res = await driveJsonFetch(
    `https://www.googleapis.com/drive/v3/files/${encodeURIComponent(fileId)}?alt=media`,
    accessToken
  );
  return await res.text();
}
