# [Draft] MANTA notification decision tree / [초안] MANTA 알림 결정 트리

> **Draft (2026-12-16).** This is a proposed design, not yet implemented in `app`. Logic and wording may change after review and pilot testing.
>
> **초안 (2026-12-16).** 제안된 설계이며 아직 `app`에 구현되지 않았습니다. 검토와 파일럿 테스트 후 로직과 표현이 바뀔 수 있습니다.

- [English](#english)
- [한국어](#한국어)

---

## English

### Assumptions

| ID | Assumption |
|---|---|
| A1 | When the phone is off-body, the user is within about 5 m, or carrying the bag it's in (about 1 m). Past 5 m, MANTA doesn't try to reach the user. |
| A2 | A quiet room means other people may be nearby, so quiet always argues against sound. |
| A3 | "Acknowledged" means the screen turned on or the phone was picked up within the escalation window. |
| A4 | A decision must take under 1 s. IMU and light are sampled continuously into a context cache. Only echo and mic bursts run on demand. |

### Steps

**Step 0: Hard rules** (no sensors run)
1. Manual mode set? **Yes:** follow manual mode.
2. In a calendar meeting and the notification is not important? **Yes:** silent visual.
3. Night hours and the notification is not important? **Yes:** silent visual.

**Step 1: Connected devices**
- Earphones connected: sound through the earphones.
- Watch paired: vibrate on the watch.
- Neither: go to step 2.

**Step 2: Is the user using the phone?**
- Touch input in the last 30 s? **Yes:** visual only.

**Step 3: Dedupe** (toggle on, important notifications bypass it)
- Same channel alerted in the last 1 min, and that alert was acknowledged? **Yes:** deliver silently (still shown in the shade).

**Step 4: Decide from cached context.** Read motion and posture from the cache.

| Context | Next check | Outcome |
|---|---|---|
| Walking (user has the phone) | Echo: tight contact (hand, tight pocket) | Vibration |
| | Echo: loose contact (coat, bag), then mic burst: loud | Sound |
| | Echo: loose contact (coat, bag), then mic burst: quiet | Strong vibration |
| Still and tilted, or proximity covered | | Pocket while seated: vibration |
| Still and flat | Face up and bright | Wake screen + short vibration |
| | Face down | Vibration only, no escalation |
| | Dark, then echo: open | Dark room: silent visual (important alerts escalate in step 5) |
| | Dark, then echo: enclosed, then mic burst: quiet | Silent (likely a library or lecture hall) |
| | Dark, then echo: enclosed, then mic burst: loud | Sound + enclosure volume offset |
| Readings conflict | | User's fallback mode |

**Step 5: Final cap and escalation.** Every outcome from steps 0 to 4 goes through this step.
1. Re-apply the cap (meeting, night, face down).
2. Important and not acknowledged within about 30 s? **Yes:** escalate one level at a time, up to 2 levels, never above the cap, and stop when the phone is picked up. **No:** delivered.

### Diagram

```mermaid
flowchart TD
  start([Notification arrives]) --> q0a{"Step 0: Manual mode set?"}
  q0a -- Yes --> l0a[Follow manual mode]
  q0a -- No --> q0b{"In a meeting AND not important?"}
  q0b -- Yes --> l0b[Silent visual]
  q0b -- No --> q0c{"Night hours AND not important?"}
  q0c -- Yes --> l0c[Silent visual]
  q0c -- No --> q1{"Step 1: Earphones or watch connected?"}
  q1 -- Earphones --> l1e[Sound through earphones]
  q1 -- Watch --> l1w[Vibrate on the watch]
  q1 -- Neither --> q2{"Step 2: Touch input in the last 30 s?"}
  q2 -- Yes --> l2[Visual only]
  q2 -- No --> q3{"Step 3: Same channel in last 1 min AND acknowledged?"}
  q3 -- Yes --> l3[Deliver silently]
  q3 -- No --> q4{"Step 4: Cached motion and posture?"}
  q4 -- Walking --> q4w{"Echo: contact?"}
  q4w -- Tight --> v1[Vibration]
  q4w -- Loose --> q4wm{"Mic: room noise?"}
  q4wm -- Loud --> s1[Sound]
  q4wm -- Quiet --> v2[Strong vibration]
  q4 -- "Still + tilted / proximity covered" --> v3[Pocket while seated: vibration]
  q4 -- "Still + flat" --> q4f{"Orientation and light?"}
  q4f -- "Face up + bright" --> v4[Wake screen + short vibration]
  q4f -- "Face down" --> v5[Vibration only, no escalation]
  q4f -- Dark --> q4d{"Echo: surroundings?"}
  q4d -- Open --> s0[Dark room: silent visual]
  q4d -- Enclosed --> q4e{"Mic: room noise?"}
  q4e -- Quiet --> s2[Silent]
  q4e -- Loud --> s3[Sound + enclosure offset]
  q4 -- "Readings conflict" --> fb[User's fallback mode]
  l0a & l0b & l0c & l1e & l1w & l2 & l3 & v1 & s1 & v2 & v3 & v4 & v5 & s0 & s2 & s3 & fb --> q5a{"Step 5: Re-apply cap"}
  q5a --> q5b{"Important AND not acknowledged in ~30 s?"}
  q5b -- Yes --> esc[Escalate one level, max 2, never above cap]
  q5b -- No --> done([Delivered])
  esc --> done
```

---

## 한국어

### 전제

| ID | 전제 |
|---|---|
| A1 | 휴대폰이 몸에서 떨어져 있을 때, 사용자는 약 5 m 이내에 있거나 휴대폰이 든 가방을 들고 있다 (약 1 m). 5 m 밖이면 MANTA는 사용자에게 알리려 하지 않는다. |
| A2 | 조용한 공간에는 주변에 사람이 있을 수 있으므로, 조용할수록 소리를 피한다. |
| A3 | "확인"은 강화 대기 시간 안에 화면이 켜지거나 휴대폰을 들어 올린 것을 뜻한다. |
| A4 | 판단은 1초 이내여야 한다. IMU와 조도는 상황 캐시에 상시 저전력으로 기록하고, 에코와 마이크만 필요할 때 측정한다. |

### 단계

**0단계: 고정 규칙** (센서 미사용)
1. 수동 모드가 설정됨? **예:** 수동 모드 설정대로 전달.
2. 일정상 회의 중이고 중요하지 않은 알림? **예:** 무음 시각 알림.
3. 야간 시간대이고 중요하지 않은 알림? **예:** 무음 시각 알림.

**1단계: 연결된 기기**
- 이어폰 연결됨: 이어폰으로 소리 알림.
- 워치 연결됨: 워치 진동.
- 없음: 2단계로.

**2단계: 휴대폰 사용 중 여부**
- 최근 30초 이내에 터치 입력이 있었음? **예:** 시각 알림만.

**3단계: 중복 억제** (옵션 켜짐, 중요 알림은 예외)
- 같은 채널의 알림이 최근 1분 이내에 있었고, 그 알림을 이미 확인했음? **예:** 무음으로 전달 (알림창에는 표시).

**4단계: 저장된 상황 정보로 판별.** 캐시에서 움직임과 자세를 읽는다.

| 상황 | 추가 판별 | 결과 |
|---|---|---|
| 걷는 중 (사용자가 휴대 중) | 에코: 밀착 (손, 몸에 붙는 주머니) | 진동 |
| | 에코: 헐거움 (외투, 가방) → 마이크: 시끄러움 | 소리 |
| | 에코: 헐거움 (외투, 가방) → 마이크: 조용함 | 강한 진동 |
| 정지 + 기울어짐, 또는 근접 센서 가려짐 | | 앉은 자세의 주머니: 진동 |
| 정지 + 수평 | 위를 향함 + 밝음 | 화면 켜기 + 짧은 진동 |
| | 뒤집힘 | 진동만 (단계적 강화 없음) |
| | 어두움 → 에코: 개방 공간 | 어두운 방: 무음 시각 알림 (중요 알림은 5단계에서 강화) |
| | 어두움 → 에코: 밀폐 공간 → 마이크: 조용함 | 무음 (도서관·강의실 추정) |
| | 어두움 → 에코: 밀폐 공간 → 마이크: 시끄러움 | 소리 + 밀폐 공간 음량 보정 |
| 측정값 상충 | | 사용자 지정 기본 모드 |

**5단계: 최종 상한 및 단계적 강화.** 0~4단계의 모든 결과는 전달 전에 이 단계를 거친다.
1. 상한 재적용 (회의, 야간, 뒤집힌 휴대폰).
2. 중요 알림이 약 30초 이내에 확인되지 않음? **예:** 한 번에 한 단계씩 강화 (최대 2단계, 상한 초과 불가, 들어 올리면 중단). **아니오:** 전달 완료.

### 다이어그램

```mermaid
flowchart TD
  start([알림 수신]) --> q0a{"0단계: 수동 모드가 설정됨?"}
  q0a -- 예 --> l0a[수동 모드 설정대로 전달]
  q0a -- 아니오 --> q0b{"회의 중이고 중요하지 않은 알림?"}
  q0b -- 예 --> l0b[무음 시각 알림]
  q0b -- 아니오 --> q0c{"야간이고 중요하지 않은 알림?"}
  q0c -- 예 --> l0c[무음 시각 알림]
  q0c -- 아니오 --> q1{"1단계: 이어폰 또는 워치 연결됨?"}
  q1 -- 이어폰 --> l1e[이어폰으로 소리 알림]
  q1 -- 워치 --> l1w[워치 진동]
  q1 -- 없음 --> q2{"2단계: 최근 30초 내 터치 입력?"}
  q2 -- 예 --> l2[시각 알림만]
  q2 -- 아니오 --> q3{"3단계: 같은 채널 1분 내 알림을 확인했음?"}
  q3 -- 예 --> l3[무음으로 전달]
  q3 -- 아니오 --> q4{"4단계: 캐시의 움직임과 자세는?"}
  q4 -- 걷는 중 --> q4w{"에코: 밀착 정도는?"}
  q4w -- 밀착 --> v1[진동]
  q4w -- 헐거움 --> q4wm{"마이크: 주변 소음은?"}
  q4wm -- 시끄러움 --> s1[소리]
  q4wm -- 조용함 --> v2[강한 진동]
  q4 -- "정지 + 기울어짐 / 근접 센서 가려짐" --> v3[앉은 자세의 주머니: 진동]
  q4 -- "정지 + 수평" --> q4f{"방향과 조도는?"}
  q4f -- "위를 향함 + 밝음" --> v4[화면 켜기 + 짧은 진동]
  q4f -- 뒤집힘 --> v5[진동만, 강화 없음]
  q4f -- 어두움 --> q4d{"에코: 주변 공간은?"}
  q4d -- 개방 공간 --> s0[어두운 방: 무음 시각 알림]
  q4d -- 밀폐 공간 --> q4e{"마이크: 주변 소음은?"}
  q4e -- 조용함 --> s2[무음]
  q4e -- 시끄러움 --> s3[소리 + 밀폐 공간 음량 보정]
  q4 -- 측정값 상충 --> fb[사용자 지정 기본 모드]
  l0a & l0b & l0c & l1e & l1w & l2 & l3 & v1 & s1 & v2 & v3 & v4 & v5 & s0 & s2 & s3 & fb --> q5a{"5단계: 상한 재적용"}
  q5a --> q5b{"중요 알림이 약 30초 내 미확인?"}
  q5b -- 예 --> esc[한 단계씩 강화, 최대 2단계, 상한 이내]
  q5b -- 아니오 --> done([전달 완료])
  esc --> done
```
