// Dashboard entry point. Feature code lives in /assets/app/.
import { setPage, bindNavigationEvents } from "./app/navigation.js";
import { bindManagementEvents } from "./app/management.js";
import { bindActorEvents } from "./app/actors.js";
import { bindScheduleEvents } from "./app/schedules.js";
import { bindNotificationEvents } from "./app/notifications.js";
import { bindCameraEvents } from "./app/cameras.js";
import { bindHistoryEvents } from "./app/history.js";
import { bindFeedEvents } from "./app/feeds.js";
import { bindSessionEvents, startApp } from "./app/session.js";

// Register listeners before fetching data so the UI remains responsive.
bindNavigationEvents();
bindManagementEvents();
bindActorEvents();
bindScheduleEvents();
bindNotificationEvents();
bindCameraEvents();
bindHistoryEvents();
bindFeedEvents();
bindSessionEvents();

startApp();
