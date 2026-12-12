## Процесс
Окружение и инструменты:
- Windows 11
- 128 Гб RAM, 24 Гб VRAM
- IntelliJ IDEA 2026.3
- Cline
- Strata
- Qwen4-35B-A3B

Выбор окружения и инструментов обусловлен стеком Java и желанием не пользоваться облачными моделями.
Потратили 0 р: железо локальное, подписок нет, инструменты бесплатные.

## Решения агента
- Пропустить имплементацию перетаскивания карточек при активных фильтрах. Не согласился, дал задачу сделать возможность перетаскивания карточку при активных фильтрах.
- При вводе метки кнопка создания новой метки размещалась под подсказками. Не согласился, дал задачу переместить ее над подсказками.
- Кнопка создания карточки была размещена под всеми карточками колонки. Не согласился, дал задачу переместить ее над всеми карточками в колонке.
- Перемещение карточек реализовано перетаскиванием, хотя явно в спеке способ перемещения не указан. Согласился.
- Добавление демо-данных сконфигурировано параметрами окружения. Согласился.

## Ошибки агента
- Агент проверял запуск приложения не в Docker, так как первоначально при заполнении AGENTS.md была неверно выбрана формулировка критерия готовности, а также в AGENTS.md было дублирование спеки. Формулировка была исправлена. 
- Агент не полностью использовал version catalog: большая часть зависимостей так и осталась захардкоженной. Замечено было уже ближе к завершению задания. Попросили агента отдельным промптом это исправить и уточнили техническую спеку.
- Указанные в board.md тесты агент не сделал. Дали ему эту задачу отдельным промптом. Пока нет идей, как переписать спеку так, чтобы агент понимал правильно.
  
## Примеры промптов

### Неудачный
```
Generate short and structured AGENTS.md file instructing agent to follow the specs in /specs folder and, for each given task, consider the task finished if the app can be run successfully, which means it starts listening for requests; not to send test requests.
```
Возникла ошибка агента номер 1.

### Удачные
#### Обвязка
```
Generate short and structured AGENTS.md file instructing agent to follow the specs in /specs folder and, for each given task, consider the task finished if the app can be run successfully in accordance with deployment specs; not to send test requests, just check that the app starts listening for requests. Don't duplicate spec content into AGENTS.md
```
#### Начало разработки, первые задачи
```
In the current project, create a full-stack web application.
Right now I need the boards page with no authorization. Consider all the other functionality out of scope at the moment.
```
```
Please add users and authorization to the existing board management functionality.
Consider all the other functionality out of scope at the moment.
```
#### Багфиксы с использованием skills
```
I've got a bug: when trying to login with valid password, I've got "Failed to fetch" error on the screen.
```
```
I've got a bug: when I open the board screen, I see it lost its styles, and no buttons work.
```
#### Исправление развертывания приложения
```
Right now Docker Compose expects POSTGRES_DB, POSTGRES_USER, and POSTGRES_PASSWORD to exist in local .env. The app must be deployed via docker compose up out of the box. Add safe default values of POSTGRES_DB, POSTGRES_USER, and POSTGRES_PASSWORD, keeping environment variables. Update the technical spec accordingly.
```
## Изменение требований
Была написана спецификация на изменение требований. Задача была разбита на три подзадачи: архитектурные изменения без изменения функционала, затем реализация функционала на бэкенде и фронтенде.
В процессе слияния новых требований со старыми агент потерял ограничение на 2 доски для одной карточки. Выяснилось это, когда его попросили пофиксить баг:
```
I've got a bug: when I open the "Product backlog" board, I still have the new "Attach to another board" button for the "Create the database migrations" card, although it's already on 2 boards (max value).
```
Агент обнаружил отсутствие требований на максимальное количество досок и задал вопрос, что делать дальше.
В результате требование было добавлено и реализовано.
