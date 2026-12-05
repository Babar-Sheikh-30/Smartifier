import { provideZonelessChangeDetection, signal } from '@angular/core';
import {
  ComponentFixture,
  DeferBlockBehavior,
  DeferBlockState,
  TestBed
} from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService, Profile, SmsSettings } from '../auth.service';
import { DashboardComponent } from './dashboard';

describe('Dashboard SMS preferences', () => {
  let fixture: ComponentFixture<DashboardComponent>;
  let component: DashboardComponent;
  let getSmsSettings: ReturnType<typeof vi.fn>;
  let updateSmsSettings: ReturnType<typeof vi.fn>;

  beforeEach(async () => {
    getSmsSettings = vi.fn().mockResolvedValue({ optedIn: false });
    updateSmsSettings = vi.fn().mockResolvedValue({ optedIn: true });
    const queryParamMap = convertToParamMap({ tab: 'notifications' });
    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      deferBlockBehavior: DeferBlockBehavior.Manual,
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap }, queryParamMap: of(queryParamMap) }
        },
        {
          provide: AuthService,
          useValue: {
            user: signal<Profile>({
              id: 'member',
              role: 'MEMBER',
              name: 'Member',
              email: 'member@example.test',
              createdAt: '',
              phoneNumber: '+14165551234',
              subscriptions: [],
              premium: false
            }),
            getSmsSettings,
            updateSmsSettings
          }
        }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(DashboardComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
    const blocks = await fixture.getDeferBlocks();
    for (const block of blocks) await block.render(DeferBlockState.Complete);
    fixture.detectChanges();
  });

  it('keeps an unsuccessful change separate from saved consent and lets the member retry', async () => {
    const notifications: HTMLElement = fixture.nativeElement.querySelector('#panel-notifications');
    const save = notifications.querySelector<HTMLButtonElement>('button[type="submit"]')!;
    const checkbox = notifications.querySelector<HTMLInputElement>('#sms-opt-in')!;
    expect(save.disabled).toBe(true);
    expect(save.getAttribute('aria-describedby')).toBe('sms-save-help');
    expect(notifications.textContent).toContain('Opted out');

    checkbox.click();
    fixture.detectChanges();
    expect(save.disabled).toBe(false);
    expect(notifications.textContent).toContain('You have an unsaved change.');

    updateSmsSettings.mockRejectedValueOnce(new Error('Offline'));
    await component.saveSmsSettings();
    fixture.detectChanges();
    expect(checkbox.checked).toBe(true);
    expect(notifications.textContent).toContain('Opted out');
    expect(notifications.querySelector('[role="alert"]')?.textContent).toContain('Save again');

    await component.saveSmsSettings();
    fixture.detectChanges();
    expect(updateSmsSettings.mock.calls).toEqual([[true], [true]]);
    expect(notifications.textContent).toContain('Opted in');
    expect(notifications.textContent).not.toContain('unsaved change');
    expect(notifications.querySelector('.form-success')?.getAttribute('role')).toBe('status');
  });

  it('blocks duplicate saves while awaiting confirmation', async () => {
    let resolve!: (settings: SmsSettings) => void;
    updateSmsSettings.mockReturnValue(
      new Promise<SmsSettings>((done) => {
        resolve = done;
      })
    );
    component.changeSmsPreference(true);
    const pending = component.saveSmsSettings();
    await component.saveSmsSettings();
    expect(updateSmsSettings).toHaveBeenCalledTimes(1);
    expect(component.smsSaving()).toBe(true);
    resolve({ optedIn: true });
    await pending;
    expect(component.smsSaving()).toBe(false);
  });

  it('does not present an unknown preference as saved and supports a load retry', async () => {
    getSmsSettings.mockRejectedValueOnce(new Error('Offline'));
    await component.loadSmsSettings();
    fixture.detectChanges();
    const notifications: HTMLElement = fixture.nativeElement.querySelector('#panel-notifications');
    expect(notifications.querySelector('#sms-opt-in')).toBeNull();
    expect(notifications.textContent).toContain('Retry loading SMS preference');

    await component.loadSmsSettings();
    fixture.detectChanges();
    expect(notifications.querySelector('#sms-opt-in')).not.toBeNull();
    expect(notifications.textContent).toContain('Opted out');
  });
});
