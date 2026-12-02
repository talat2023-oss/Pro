import React from 'react';
import {
  Bell,
  BellRing,
  CalendarCheck,
  CalendarDays,
  CheckCheck,
  Megaphone,
  MessageSquare,
  Scale,
  Trash2,
  UserCheck,
  Wallet
} from 'lucide-react';
import type { WebNotificationCategory, WebNotificationItem } from '../lib/notifications';
import { t } from '../lib/i18n';
import { Modal } from './UiPrimitives';

function categoryBadgeMeta(cat: WebNotificationCategory, isAr: boolean): {
  label: string;
  chipClass: string;
  icon: React.ReactNode;
} {
  switch (cat) {
    case 'LEAVE':
      return {
        label: t('إجازة', 'Leave', isAr),
        chipClass: 'bg-indigo-100 text-indigo-700 dark:bg-indigo-950/60 dark:text-indigo-300',
        icon: <CalendarCheck className="h-4 w-4" />
      };
    case 'COMMENT':
      return {
        label: t('تعليق', 'Comment', isAr),
        chipClass: 'bg-amber-100 text-amber-800 dark:bg-amber-950/60 dark:text-amber-300',
        icon: <MessageSquare className="h-4 w-4" />
      };
    case 'BALANCE':
      return {
        label: t('رصيد', 'Balance', isAr),
        chipClass: 'bg-cyan-100 text-cyan-800 dark:bg-cyan-950/60 dark:text-cyan-300',
        icon: <Scale className="h-4 w-4" />
      };
    case 'ATTENDANCE':
      return {
        label: t('حضور', 'Attendance', isAr),
        chipClass: 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300',
        icon: <CalendarDays className="h-4 w-4" />
      };
    case 'SALARY':
      return {
        label: t('راتب', 'Salary', isAr),
        chipClass: 'bg-teal-100 text-teal-800 dark:bg-teal-950/60 dark:text-teal-300',
        icon: <Wallet className="h-4 w-4" />
      };
    case 'PROFILE':
      return {
        label: t('حساب', 'Profile', isAr),
        chipClass: 'bg-violet-100 text-violet-800 dark:bg-violet-950/60 dark:text-violet-300',
        icon: <UserCheck className="h-4 w-4" />
      };
    default:
      return {
        label: t('إدارة', 'Policy', isAr),
        chipClass: 'bg-rose-100 text-rose-800 dark:bg-rose-950/60 dark:text-rose-300',
        icon: <Megaphone className="h-4 w-4" />
      };
  }
}

function formatNotifTime(ms: number, isAr: boolean): string {
  if (!ms) return '';
  try {
    return new Date(ms).toLocaleString(isAr ? 'ar-EG' : 'en-US', {
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    });
  } catch {
    return '';
  }
}

export function NotificationsModal({
  open,
  onClose,
  isAr,
  notifications,
  unreadCount,
  browserPermission,
  onRequestBrowserPermission,
  onOpenNotification,
  onMarkAllRead,
  onClearAll
}: {
  open: boolean;
  onClose: () => void;
  isAr: boolean;
  notifications: WebNotificationItem[];
  unreadCount: number;
  browserPermission: NotificationPermission | 'unsupported';
  onRequestBrowserPermission: () => void;
  onOpenNotification: (item: WebNotificationItem) => void;
  onMarkAllRead: () => void;
  onClearAll: () => void;
}) {
  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t(`الإشعارات والتنبيهات (${unreadCount} غير مقروء)`, `Notifications (${unreadCount} unread)`, isAr)}
      maxWidth="max-w-xl"
    >
      <div className="space-y-3">
        {browserPermission === 'default' && (
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-indigo-200 bg-indigo-50 px-3.5 py-2.5 text-xs dark:border-indigo-900 dark:bg-indigo-950/50">
            <div className="flex items-center gap-2 font-bold text-indigo-900 dark:text-indigo-200">
              <BellRing className="h-4 w-4 shrink-0 text-indigo-600 dark:text-indigo-300" />
              <span>
                {t(
                  'فعّل إشعارات المتصفح ليصلك تنبيه فوري عند أي طلب أو رد جديد.',
                  'Enable browser alerts for instant leave & admin update notifications.',
                  isAr
                )}
              </span>
            </div>
            <button
              type="button"
              onClick={onRequestBrowserPermission}
              className="rounded-xl bg-indigo-600 px-3 py-1.5 text-[11px] font-bold text-white hover:opacity-90"
            >
              {t('تفعيل إشعارات المتصفح', 'Enable Alerts', isAr)}
            </button>
          </div>
        )}

        {notifications.length > 0 && (
          <div className="flex flex-wrap items-center justify-end gap-2">
            {unreadCount > 0 && (
              <button
                type="button"
                onClick={onMarkAllRead}
                className="inline-flex items-center gap-1 rounded-xl border border-border bg-surface-variant px-3 py-1.5 text-xs font-bold text-text-main hover:opacity-80"
              >
                <CheckCheck className="h-3.5 w-3.5 text-emerald-600" />
                <span>{t('تحديد الكل كمقروء', 'Mark All Read', isAr)}</span>
              </button>
            )}
            <button
              type="button"
              onClick={onClearAll}
              className="inline-flex items-center gap-1 rounded-xl bg-rose-100 px-3 py-1.5 text-xs font-bold text-rose-700 hover:bg-rose-200 dark:bg-rose-950/50 dark:text-rose-300"
            >
              <Trash2 className="h-3.5 w-3.5" />
              <span>{t('مسح الكل', 'Clear All', isAr)}</span>
            </button>
          </div>
        )}

        {notifications.length === 0 ? (
          <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-border py-10 text-center">
            <Bell className="mb-2 h-8 w-8 text-text-muted opacity-50" />
            <p className="text-xs font-bold text-text-muted">
              {t('لا توجد إشعارات حالياً.', 'No notifications yet.', isAr)}
            </p>
          </div>
        ) : (
          <div className="space-y-2">
            {notifications.map((item) => {
              const meta = categoryBadgeMeta(item.category, isAr);
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => onOpenNotification(item)}
                  className={`w-full rounded-2xl border p-3.5 text-start transition hover:shadow-sm ${
                    item.isRead
                      ? 'border-border bg-surface opacity-80'
                      : 'border-indigo-300 bg-indigo-50/60 dark:border-indigo-700 dark:bg-indigo-950/30'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <span className={`inline-flex items-center gap-1 rounded-lg px-2 py-0.5 text-[10px] font-extrabold ${meta.chipClass}`}>
                        {meta.icon}
                        <span>{meta.label}</span>
                      </span>
                      {!item.isRead && (
                        <span className="h-2 w-2 rounded-full bg-rose-600" aria-label="Unread" />
                      )}
                    </div>
                    <span className="text-[10px] font-semibold text-text-muted">
                      {formatNotifTime(item.createdAtMs, isAr)}
                    </span>
                  </div>
                  <div className="mt-1.5 text-xs font-extrabold text-text-main">
                    {isAr ? item.titleAr : item.titleEn}
                  </div>
                  <p className="mt-0.5 whitespace-pre-line text-xs text-text-muted">
                    {isAr ? item.bodyAr : item.bodyEn}
                  </p>
                </button>
              );
            })}
          </div>
        )}
      </div>
    </Modal>
  );
}

export function UnreadNotificationsCard({
  isAr,
  unreadNotifications,
  onOpenNotification,
  onOpenAll,
  onMarkAllRead
}: {
  isAr: boolean;
  unreadNotifications: WebNotificationItem[];
  onOpenNotification: (item: WebNotificationItem) => void;
  onOpenAll: () => void;
  onMarkAllRead: () => void;
}) {
  if (unreadNotifications.length === 0) return null;
  const preview = unreadNotifications.slice(0, 3);
  return (
    <div className="rounded-3xl border border-indigo-200 bg-indigo-50/70 p-4 shadow-sm dark:border-indigo-800 dark:bg-indigo-950/30">
      <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <BellRing className="h-4 w-4 text-indigo-600 dark:text-indigo-300" />
          <h3 className="text-xs font-extrabold text-text-main">
            {t(`أحدث الإشعارات والتحديثات (${unreadNotifications.length})`, `Latest Updates & Notifications (${unreadNotifications.length})`, isAr)}
          </h3>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onMarkAllRead}
            className="text-[11px] font-bold text-emerald-700 hover:underline dark:text-emerald-300"
          >
            {t('تحديد كمقروء', 'Mark Read', isAr)}
          </button>
          <button
            type="button"
            onClick={onOpenAll}
            className="rounded-lg bg-indigo-600 px-2.5 py-1 text-[11px] font-bold text-white hover:opacity-90"
          >
            {t('عرض الكل', 'View All', isAr)}
          </button>
        </div>
      </div>
      <div className="space-y-2">
        {preview.map((item) => {
          const meta = categoryBadgeMeta(item.category, isAr);
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onOpenNotification(item)}
              className="flex w-full items-start justify-between gap-2 rounded-2xl border border-border bg-surface px-3 py-2 text-start hover:bg-surface-variant"
            >
              <div className="min-w-0 flex-1">
                <div className="flex items-center gap-1.5">
                  <span className={`inline-flex items-center gap-1 rounded-md px-1.5 py-0.5 text-[10px] font-bold ${meta.chipClass}`}>
                    {meta.label}
                  </span>
                  <span className="truncate text-xs font-extrabold text-text-main">
                    {isAr ? item.titleAr : item.titleEn}
                  </span>
                </div>
                <p className="mt-0.5 truncate text-[11px] text-text-muted">
                  {isAr ? item.bodyAr : item.bodyEn}
                </p>
              </div>
              <span className="shrink-0 text-[10px] font-semibold text-text-muted">
                {formatNotifTime(item.createdAtMs, isAr)}
              </span>
            </button>
          );
        })}
      </div>
    </div>
  );
}
